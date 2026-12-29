package com.sakshi.flashsale.stock;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import com.sakshi.flashsale.sale.InventoryRepository;

// A fast copy of each sale's stock in Redis. Only a filter: the database decrement stays the
// source of truth, so a wrong Redis value can cost extra DB calls but never an oversell.
@Component
public class StockGate {

    private static final Logger log = LoggerFactory.getLogger(StockGate.class);
    private static final Duration KEY_TTL = Duration.ofDays(1);

    // Check and take in one atomic step: 1 = taken, 0 = not enough left, -1 = key not loaded yet
    private static final RedisScript<Long> RESERVE = new DefaultRedisScript<>("""
            local left = redis.call('GET', KEYS[1])
            if not left then return -1 end
            if tonumber(left) < tonumber(ARGV[1]) then return 0 end
            redis.call('DECRBY', KEYS[1], ARGV[1])
            return 1
            """, Long.class);

    // Give units back only if the key still exists; re-creating an expired key would load a wrong number
    private static final RedisScript<Long> RELEASE = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 0 then return -1 end
            return redis.call('INCRBY', KEYS[1], ARGV[1])
            """, Long.class);

    private final StringRedisTemplate redis;
    private final InventoryRepository inventoryRepository;
    private final boolean enabled;

    public StockGate(StringRedisTemplate redis, InventoryRepository inventoryRepository,
                     @Value("${stock-gate.enabled:true}") boolean enabled) {
        this.redis = redis;
        this.inventoryRepository = inventoryRepository;
        this.enabled = enabled;
    }

    public StockReservation reserve(Long flashSaleId, int quantity) {
        if (!enabled) {
            return StockReservation.BYPASSED;
        }
        try {
            long result = runReserve(flashSaleId, quantity);
            if (result == -1 && warm(flashSaleId)) {
                result = runReserve(flashSaleId, quantity);      // first request for this sale loads the key
            }
            if (result == 1) {
                return StockReservation.RESERVED;
            }
            return result == 0 ? StockReservation.SOLD_OUT : StockReservation.BYPASSED;
        } catch (DataAccessException exception) {
            // Fail open to the database: slower, still correct
            log.warn("Stock gate unavailable, using the database only: {}", exception.getMessage());
            return StockReservation.BYPASSED;
        }
    }

    // Called when the database refused an order the gate had let through
    public void release(Long flashSaleId, int quantity) {
        try {
            redis.execute(RELEASE, List.of(key(flashSaleId)), String.valueOf(quantity));
        } catch (DataAccessException exception) {
            log.warn("Could not return {} unit(s) to the stock gate for sale {}; reconcile will fix it",
                    quantity, flashSaleId);
        }
    }

    // Overwrites the Redis copy with the database number; used by the reconcile job
    public void refresh(Long flashSaleId, int available) {
        if (enabled) {
            redis.opsForValue().set(key(flashSaleId), String.valueOf(available), KEY_TTL);
        }
    }

    private long runReserve(Long flashSaleId, int quantity) {
        Long result = redis.execute(RESERVE, List.of(key(flashSaleId)), String.valueOf(quantity));
        return result == null ? -1 : result;
    }

    // SET NX: if two requests warm at once, only the first value is kept
    private boolean warm(Long flashSaleId) {
        return inventoryRepository.findByFlashSaleId(flashSaleId)
                .map(inventory -> {
                    redis.opsForValue().setIfAbsent(key(flashSaleId),
                            String.valueOf(inventory.getAvailableQuantity()), KEY_TTL);
                    return true;
                })
                .orElse(false);
    }

    static String key(Long flashSaleId) {
        return "stock:sale:" + flashSaleId;
    }
}
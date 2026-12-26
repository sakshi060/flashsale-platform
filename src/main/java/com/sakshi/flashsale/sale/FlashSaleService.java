package com.sakshi.flashsale.sale;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.sakshi.flashsale.aspect.LogExecutionTime;
import com.sakshi.flashsale.config.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.exceptions.BadRequestException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;

@Service
public class FlashSaleService {

    private final FlashSaleRepository flashSaleRepository;
    private final InventoryRepository inventoryRepository;
    private final ProductRepository productRepository;

    public FlashSaleService(FlashSaleRepository flashSaleRepository,
                            InventoryRepository inventoryRepository,
                            ProductRepository productRepository) {
        this.flashSaleRepository = flashSaleRepository;
        this.inventoryRepository = inventoryRepository;
        this.productRepository = productRepository;
    }

    // A new sale must show up in the live list without waiting for the TTL
    @CacheEvict(cacheNames = CacheConfig.LIVE_SALES, allEntries = true)
    @Transactional
    public FlashSaleDTO createFlashSale(FlashSaleDTO input) {
        ProductEntity product = productRepository.findById(input.getProductId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id: " + input.getProductId()));

        if (input.getSalePrice().compareTo(product.getPrice()) >= 0) {
            throw new BadRequestException(
                    "Sale price must be lower than the product price " + product.getPrice());
        }
        if (input.getPerUserLimit() > input.getTotalQuantity()) {
            throw new BadRequestException("Per-user limit cannot exceed total quantity");
        }

        FlashSaleEntity flashSale = new FlashSaleEntity(null, product, input.getSalePrice(),
                input.getStartTime(), input.getEndTime(), input.getPerUserLimit());
        FlashSaleEntity savedSale = flashSaleRepository.save(flashSale);

        InventoryEntity inventory = new InventoryEntity(null, savedSale,
                input.getTotalQuantity(), input.getTotalQuantity(), null);
        InventoryEntity savedInventory = inventoryRepository.save(inventory);

        return toDTO(savedSale, savedInventory);
    }

    @Transactional(readOnly = true)
    public FlashSaleDTO getFlashSaleById(Long flashSaleId) {
        InventoryEntity inventory = inventoryRepository.findByFlashSaleId(flashSaleId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Flash sale not found with id: " + flashSaleId));
        return toDTO(inventory.getFlashSale(), inventory);
    }

    // Display only: stock here may be up to 5s old; the order path always checks the DB atomically
    @Cacheable(cacheNames = CacheConfig.LIVE_SALES, key = "'live'")
    @Transactional(readOnly = true)
    public List<FlashSaleDTO> getLiveFlashSales() {
        Instant now = Instant.now();
        List<FlashSaleEntity> liveSales = flashSaleRepository.findByStartTimeBeforeAndEndTimeAfter(now, now);
        if (liveSales.isEmpty()) {
            return List.of();
        }

        List<Long> saleIds = liveSales.stream().map(FlashSaleEntity::getId).toList();
        Map<Long, InventoryEntity> inventoryBySaleId = inventoryRepository.findByFlashSaleIdIn(saleIds).stream()
                .collect(Collectors.toMap(inventory -> inventory.getFlashSale().getId(), Function.identity()));

        return liveSales.stream()
                .map(sale -> toDTO(sale, inventoryBySaleId.get(sale.getId())))
                .toList();
    }

    private FlashSaleDTO toDTO(FlashSaleEntity sale, InventoryEntity inventory) {
        FlashSaleDTO dto = new FlashSaleDTO();
        dto.setId(sale.getId());
        dto.setProductId(sale.getProduct().getId());
        dto.setProductName(sale.getProduct().getName());
        dto.setSalePrice(sale.getSalePrice());
        dto.setStartTime(sale.getStartTime());
        dto.setEndTime(sale.getEndTime());
        dto.setPerUserLimit(sale.getPerUserLimit());
        dto.setTotalQuantity(inventory.getTotalQuantity());
        dto.setAvailableQuantity(inventory.getAvailableQuantity());
        dto.setStatus(statusAt(sale, Instant.now()));
        return dto;
    }

    public static SaleStatus statusAt(FlashSaleEntity sale, Instant now) {
        if (now.isBefore(sale.getStartTime())) return SaleStatus.SCHEDULED;
        if (now.isBefore(sale.getEndTime())) return SaleStatus.LIVE;
        return SaleStatus.ENDED;
    }
}
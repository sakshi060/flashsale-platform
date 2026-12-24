package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.sale.InventoryRepository;

// No @Transactional: every thread must run its own real transaction
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrderConcurrencyIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private FlashSaleService flashSaleService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Test
    void fiftyBuyersForFiveUnits_exactlyFiveWin_noOversell() throws InterruptedException {
        Long saleId = createLiveSale(5, 1);

        ConcurrencyResult result = runConcurrently(50, i -> new PlaceOrderRequest(saleId, (long) i + 1, 1));

        assertThat(result.unexpected()).isEmpty();
        assertThat(result.successes()).isEqualTo(5);
        assertThat(result.conflicts()).isEqualTo(45);
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isZero();
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(5);
    }

    @Test
    void oneUserFiringTenRequests_getsOnlyHisLimit() throws InterruptedException {
        Long saleId = createLiveSale(100, 2);

        ConcurrencyResult result = runConcurrently(10, i -> new PlaceOrderRequest(saleId, 42L, 1));

        assertThat(result.unexpected()).isEmpty();
        assertThat(result.successes()).isEqualTo(2);
        assertThat(result.conflicts()).isEqualTo(8);
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(98);
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(2);
    }

    // Starts all requests at the same instant and counts how each one ended
    private ConcurrencyResult runConcurrently(int threads, IntFunction<PlaceOrderRequest> requestFor)
            throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);     // every thread is waiting at the gate
        CountDownLatch start = new CountDownLatch(1);           // the gate itself
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        Queue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        for (int i = 0; i < threads; i++) {
            final int index = i;                                // lambdas need an effectively final variable
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    orderService.placeOrder(requestFor.apply(index));
                    successes.incrementAndGet();
                } catch (ConflictException exception) {
                    conflicts.incrementAndGet();
                } catch (Throwable throwable) {
                    unexpected.add(throwable);
                }
            });
        }

        ready.await();          // wait until all threads are parked at the gate
        start.countDown();      // open the gate: all threads fire together
        pool.shutdown();
        assertThat(pool.awaitTermination(90, TimeUnit.SECONDS)).isTrue();

        return new ConcurrencyResult(successes.get(), conflicts.get(), List.copyOf(unexpected));
    }

    private Long createLiveSale(int quantity, int perUserLimit) {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(1000);
        ProductEntity savedProduct = productRepository.save(product);

        FlashSaleDTO input = new FlashSaleDTO();
        input.setProductId(savedProduct.getId());
        input.setSalePrice(new BigDecimal("49999.00"));
        input.setStartTime(Instant.now().minus(Duration.ofMinutes(5)));
        input.setEndTime(Instant.now().plus(Duration.ofHours(2)));
        input.setPerUserLimit(perUserLimit);
        input.setTotalQuantity(quantity);
        return flashSaleService.createFlashSale(input).getId();
    }

    private record ConcurrencyResult(int successes, int conflicts, List<Throwable> unexpected) {
    }
}
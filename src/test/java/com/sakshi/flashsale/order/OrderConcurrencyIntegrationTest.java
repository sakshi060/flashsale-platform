package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.sakshi.flashsale.TestUsers;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.sale.InventoryRepository;
import com.sakshi.flashsale.user.UserRepository;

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

    @Autowired
    private UserRepository userRepository;

    @Test
    void fiftyBuyersForFiveUnits_exactlyFiveWin_noOversell() throws InterruptedException {
        Long saleId = createLiveSale(5, 1);
        // Users are created before the gate opens, so creating them is not part of the race
        List<Long> buyers = IntStream.range(0, 50).mapToObj(i -> TestUsers.create(userRepository)).toList();

        ConcurrencyResult result = runConcurrently(50,
                i -> new PlaceOrderRequest(saleId, buyers.get(i), 1),
                i -> UUID.randomUUID().toString());

        assertThat(result.unexpected()).isEmpty();
        assertThat(result.created()).isEqualTo(5);
        assertThat(result.conflicts()).isEqualTo(45);
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isZero();
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(5);
    }

    @Test
    void oneUserFiringTenDifferentClicks_getsOnlyHisLimit() throws InterruptedException {
        Long saleId = createLiveSale(100, 2);
        Long buyer = TestUsers.create(userRepository);

        ConcurrencyResult result = runConcurrently(10,
                i -> new PlaceOrderRequest(saleId, buyer, 1),
                i -> UUID.randomUUID().toString());          // ten separate clicks: ten keys

        assertThat(result.unexpected()).isEmpty();
        assertThat(result.created()).isEqualTo(2);
        assertThat(result.conflicts()).isEqualTo(8);
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(98);
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(2);
    }

    @Test
    void tenParallelRetriesOfOneClick_createExactlyOneOrder() throws InterruptedException {
        Long saleId = createLiveSale(100, 5);
        Long buyer = TestUsers.create(userRepository);
        String sameKey = UUID.randomUUID().toString();

        ConcurrencyResult result = runConcurrently(10,
                i -> new PlaceOrderRequest(saleId, buyer, 1),
                i -> sameKey);                                // one click retried ten times

        assertThat(result.unexpected()).isEmpty();
        assertThat(result.created()).isEqualTo(1);
        assertThat(result.replayed()).isEqualTo(9);
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(99);
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(1);
    }

    // Starts all requests at the same instant and counts how each one ended
    private ConcurrencyResult runConcurrently(int threads, IntFunction<PlaceOrderRequest> requestFor,
                                              IntFunction<String> keyFor) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);     // every thread is waiting at the gate
        CountDownLatch start = new CountDownLatch(1);           // the gate itself
        AtomicInteger created = new AtomicInteger();
        AtomicInteger replayed = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        Queue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        for (int i = 0; i < threads; i++) {
            final int index = i;                                // lambdas need an effectively final variable
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    PlaceOrderResult result = orderService.placeOrder(requestFor.apply(index), keyFor.apply(index));
                    if (result.replayed()) {
                        replayed.incrementAndGet();
                    } else {
                        created.incrementAndGet();
                    }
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

        return new ConcurrencyResult(created.get(), replayed.get(), conflicts.get(), List.copyOf(unexpected));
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

    private record ConcurrencyResult(int created, int replayed, int conflicts, List<Throwable> unexpected) {
    }
}
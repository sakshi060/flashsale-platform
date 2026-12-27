package com.sakshi.flashsale.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.sakshi.flashsale.TestUsers;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.order.OrderService;
import com.sakshi.flashsale.order.PlaceOrderRequest;
import com.sakshi.flashsale.order.PlaceOrderResult;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.user.UserRepository;

// Real transactions and the real thread pool; the sender is a spy so we can see when, where and how often it runs
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrderConfirmationIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private FlashSaleService flashSaleService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private ConfirmationSender confirmationSender;

    @Test
    void committedOrder_sendsOneConfirmation_onTheNotificationPool() throws Exception {
        // A future, not a plain variable: get() waits until the other thread has written the name
        CompletableFuture<String> senderThread = new CompletableFuture<>();
        doAnswer(invocation -> {
            senderThread.complete(Thread.currentThread().getName());
            return invocation.callRealMethod();
        }).when(confirmationSender).send(any());

        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)));
        PlaceOrderResult result = orderService.placeOrder(
                new PlaceOrderRequest(saleId, TestUsers.create(userRepository), 1), UUID.randomUUID().toString());

        // Blocks until the async send has run (or fails after 5 s), so the name is never read too early
        assertThat(senderThread.get(5, TimeUnit.SECONDS)).startsWith("notify-");     // not the caller's thread
        verify(confirmationSender).send(argThat(event -> event.orderId().equals(result.order().getId())));
    }

    @Test
    void rolledBackOrder_sendsNothing() {
        Long saleId = createSale(Instant.now().plus(Duration.ofHours(1)));     // not live yet

        assertThatThrownBy(() -> orderService.placeOrder(
                new PlaceOrderRequest(saleId, TestUsers.create(userRepository), 1), UUID.randomUUID().toString()))
                .isInstanceOf(ConflictException.class);

        // Give the pool time to (wrongly) run, then check it never did
        verify(confirmationSender, after(1_000).never()).send(any());
    }

    @Test
    void retriedClick_sendsOnlyOneConfirmation() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)));
        Long buyer = TestUsers.create(userRepository);
        String key = UUID.randomUUID().toString();

        orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, 1), key);
        orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, 1), key);     // idempotent replay

        verify(confirmationSender, after(1_500).times(1)).send(any());
    }

    private Long createSale(Instant start) {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(100);
        Long productId = productRepository.save(product).getId();

        FlashSaleDTO input = new FlashSaleDTO();
        input.setProductId(productId);
        input.setSalePrice(new BigDecimal("49999.00"));
        input.setStartTime(start);
        input.setEndTime(Instant.now().plus(Duration.ofHours(2)));
        input.setPerUserLimit(5);
        input.setTotalQuantity(10);
        return flashSaleService.createFlashSale(input).getId();
    }
}
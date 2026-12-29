package com.sakshi.flashsale.notification;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.sakshi.flashsale.TestUsers;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.order.OrderPlacedEvent;
import com.sakshi.flashsale.order.OrderService;
import com.sakshi.flashsale.order.PlaceOrderRequest;
import com.sakshi.flashsale.order.PlaceOrderResult;
import com.sakshi.flashsale.outbox.KafkaTopics;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.user.UserRepository;

import tools.jackson.databind.json.JsonMapper;

// The whole road with real Postgres and real Kafka: order -> outbox row -> publisher -> topic -> consumer -> sender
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

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    @MockitoSpyBean
    private ConfirmationSender confirmationSender;

    @Test
    void committedOrder_reachesTheSender_throughOutboxAndKafka() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)));
        PlaceOrderResult result = orderService.placeOrder(
                new PlaceOrderRequest(saleId, TestUsers.create(userRepository), 1), UUID.randomUUID().toString());
        Long orderId = result.order().getId();

        // poller (1 s) + Kafka + consumer group join: allow up to 20 s
        verify(confirmationSender, timeout(20_000)).send(argThat(event -> event.orderId().equals(orderId)));
    }

    @Test
    void rolledBackOrder_leavesNoEvent_soNothingIsSent() {
        Long saleId = createSale(Instant.now().plus(Duration.ofHours(1)));     // not live yet

        assertThatThrownBy(() -> orderService.placeOrder(
                new PlaceOrderRequest(saleId, TestUsers.create(userRepository), 1), UUID.randomUUID().toString()))
                .isInstanceOf(ConflictException.class);

        verify(confirmationSender, after(5_000).never()).send(argThat(event -> event.flashSaleId().equals(saleId)));
    }

    @Test
    void retriedClick_sendsOnlyOneConfirmation() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)));
        Long buyer = TestUsers.create(userRepository);
        String key = UUID.randomUUID().toString();

        Long orderId = orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, 1), key).order().getId();
        orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, 1), key);     // idempotent replay: no new event

        verify(confirmationSender, timeout(20_000)).send(argThat(event -> event.orderId().equals(orderId)));
        verify(confirmationSender, after(3_000).times(1)).send(argThat(event -> event.orderId().equals(orderId)));
    }

    @Test
    void sameEventDeliveredTwice_isHandledOnce() throws Exception {
        // What a publisher crash between "sent" and "marked published" looks like to the consumer
        OrderPlacedEvent event = new OrderPlacedEvent(UUID.randomUUID(), 900_000L, 1L, 1L, 1, BigDecimal.ONE);
        String payload = jsonMapper.writeValueAsString(event);

        kafkaTemplate.send(KafkaTopics.ORDER_PLACED, "900000", payload).get(10, TimeUnit.SECONDS);
        kafkaTemplate.send(KafkaTopics.ORDER_PLACED, "900000", payload).get(10, TimeUnit.SECONDS);

        verify(confirmationSender, timeout(20_000)).send(argThat(e -> e.eventId().equals(event.eventId())));
        verify(confirmationSender, after(3_000).times(1)).send(argThat(e -> e.eventId().equals(event.eventId())));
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
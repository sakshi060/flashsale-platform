package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.sakshi.flashsale.TestUsers;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.user.UserRepository;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

// The registry is shared by every test in this context, so each test compares counts before and after
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureMetrics       // tests turn metrics export off by default; this brings the Prometheus registry back
@Import(TestcontainersConfiguration.class)
class OrderMetricsIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private MeterRegistry meterRegistry;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FlashSaleService flashSaleService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void placedOrder_isCountedAsPlaced() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)));
        long before = count("placed", "none");

        orderService.placeOrder(new PlaceOrderRequest(saleId, TestUsers.create(userRepository), 1),
                UUID.randomUUID().toString());

        assertThat(count("placed", "none")).isEqualTo(before + 1);
    }

    @Test
    void rejection_isCountedWithItsReasonCode() {
        Long notLiveSale = createSale(Instant.now().plus(Duration.ofHours(1)));
        long before = count("rejected", "not_live");

        assertThatThrownBy(() -> orderService.placeOrder(
                new PlaceOrderRequest(notLiveSale, TestUsers.create(userRepository), 1), UUID.randomUUID().toString()))
                .isInstanceOf(OrderRejectedException.class);

        assertThat(count("rejected", "not_live")).isEqualTo(before + 1);
    }

    @Test
    void retriedClick_isCountedAsReplayed_notAsASecondOrder() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)));
        Long buyer = TestUsers.create(userRepository);
        String key = UUID.randomUUID().toString();
        long placedBefore = count("placed", "none");
        long replayedBefore = count("replayed", "none");

        orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, 1), key);
        orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, 1), key);

        assertThat(count("placed", "none")).isEqualTo(placedBefore + 1);
        assertThat(count("replayed", "none")).isEqualTo(replayedBefore + 1);
    }

    @Test
    void prometheusEndpoint_isPublic_andExposesOrderAndPoolMetrics() throws Exception {
        orderService.placeOrder(new PlaceOrderRequest(createSale(Instant.now().minus(Duration.ofMinutes(5))),
                TestUsers.create(userRepository), 1), UUID.randomUUID().toString());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("flashsale_orders_seconds_count")))
                .andExpect(content().string(containsString("hikaricp_connections_active")));
    }

    // 0 when the timer for these tags doesn't exist yet
    private long count(String outcome, String reason) {
        Timer timer = meterRegistry.find("flashsale.orders").tags("outcome", outcome, "reason", reason).timer();
        return timer == null ? 0 : timer.count();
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
        input.setPerUserLimit(2);
        input.setTotalQuantity(10);
        return flashSaleService.createFlashSale(input).getId();
    }
}
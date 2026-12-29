package com.sakshi.flashsale.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.sakshi.flashsale.TestUsers;
import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.order.OrderRejectedException;
import com.sakshi.flashsale.order.OrderRepository;
import com.sakshi.flashsale.order.OrderService;
import com.sakshi.flashsale.order.PlaceOrderRequest;
import com.sakshi.flashsale.order.RejectionReason;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.sale.InventoryRepository;
import com.sakshi.flashsale.user.UserRepository;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class StockGateIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private StockReconcileJob reconcileJob;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private FlashSaleService flashSaleService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void soldOutSale_isRefusedAtTheGate_andTheDatabaseIsUntouched() {
        Long saleId = createLiveSale(1, 1);
        order(saleId, TestUsers.create(userRepository), 1);        // takes the only unit, loads the gate

        assertThatThrownBy(() -> order(saleId, TestUsers.create(userRepository), 1))
                .isInstanceOf(OrderRejectedException.class)
                .extracting(e -> ((OrderRejectedException) e).getReason())
                .isEqualTo(RejectionReason.SOLD_OUT_AT_GATE);       // stopped by Redis, not by the DB

        assertThat(redis.opsForValue().get(StockGate.key(saleId))).isEqualTo("0");
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(1);
    }

    @Test
    void orderRefusedByTheDatabase_givesItsUnitBackToTheGate() {
        Long saleId = createLiveSale(10, 1);                        // one per user
        Long buyer = TestUsers.create(userRepository);
        order(saleId, buyer, 1);
        assertThat(redis.opsForValue().get(StockGate.key(saleId))).isEqualTo("9");

        // the gate lets this through (9 left), the database refuses it (user limit), so the unit returns
        assertThatThrownBy(() -> order(saleId, buyer, 1)).isInstanceOf(OrderRejectedException.class);

        assertThat(redis.opsForValue().get(StockGate.key(saleId))).isEqualTo("9");
    }

    @Test
    void reconcile_resetsADriftedGateToTheDatabaseNumber() {
        Long saleId = createLiveSale(10, 5);
        order(saleId, TestUsers.create(userRepository), 1);         // DB and Redis both at 9
        redis.opsForValue().set(StockGate.key(saleId), "2");        // simulate drift, e.g. a crash mid-order

        reconcileJob.reconcile();

        assertThat(redis.opsForValue().get(StockGate.key(saleId))).isEqualTo("9");
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(9);
    }

    private void order(Long saleId, Long buyer, int quantity) {
        orderService.placeOrder(new PlaceOrderRequest(saleId, buyer, quantity), UUID.randomUUID().toString());
    }

    private Long createLiveSale(int units, int perUserLimit) {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(100);
        Long productId = productRepository.save(product).getId();

        FlashSaleDTO input = new FlashSaleDTO();
        input.setProductId(productId);
        input.setSalePrice(new BigDecimal("49999.00"));
        input.setStartTime(Instant.now().minus(Duration.ofMinutes(5)));
        input.setEndTime(Instant.now().plus(Duration.ofHours(2)));
        input.setPerUserLimit(perUserLimit);
        input.setTotalQuantity(units);
        return flashSaleService.createFlashSale(input).getId();
    }
}
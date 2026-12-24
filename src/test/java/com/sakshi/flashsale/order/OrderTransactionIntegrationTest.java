package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.IllegalTransactionStateException;

import com.sakshi.flashsale.TestcontainersConfiguration;
import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.product.ProductRepository;
import com.sakshi.flashsale.sale.FlashSaleDTO;
import com.sakshi.flashsale.sale.FlashSaleService;
import com.sakshi.flashsale.sale.InventoryRepository;

// No @Transactional on the class: we want real commits and rollbacks, like production
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class OrderTransactionIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private PurchaseAttemptService purchaseAttemptService;

    @Autowired
    private FlashSaleService flashSaleService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private PurchaseAttemptRepository purchaseAttemptRepository;

    @Test
    void successfulOrder_commitsStockOrderAndAttemptTogether() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)), 10);

        orderService.placeOrder(new PlaceOrderRequest(saleId, 1L, 2), UUID.randomUUID().toString());

        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(8);
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(1);
        assertThat(purchaseAttemptRepository.findByFlashSaleId(saleId))
                .extracting(PurchaseAttemptEntity::getOutcome)
                .containsExactly(AttemptOutcome.SUCCESS);
    }

    @Test
    void rejectedOrder_rollsBackButRejectionIsKept() {
        Long saleId = createSale(Instant.now().plus(Duration.ofHours(1)), 10);   // not live yet

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderRequest(saleId, 1L, 1),
                UUID.randomUUID().toString()))
                .isInstanceOf(ConflictException.class);

        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(10);
        assertThat(orderRepository.countByFlashSaleId(saleId)).isZero();

        List<PurchaseAttemptEntity> attempts = purchaseAttemptRepository.findByFlashSaleId(saleId);
        assertThat(attempts).hasSize(1);
        assertThat(attempts.getFirst().getOutcome()).isEqualTo(AttemptOutcome.REJECTED);
        assertThat(attempts.getFirst().getReason()).isEqualTo("Flash sale is not live");
    }

    @Test
    void sequentialRetryWithSameKey_returnsSameOrderAndTakesStockOnce() {
        Long saleId = createSale(Instant.now().minus(Duration.ofMinutes(5)), 10);
        String key = UUID.randomUUID().toString();

        PlaceOrderResult first = orderService.placeOrder(new PlaceOrderRequest(saleId, 1L, 1), key);
        PlaceOrderResult retry = orderService.placeOrder(new PlaceOrderRequest(saleId, 1L, 1), key);

        assertThat(first.replayed()).isFalse();
        assertThat(retry.replayed()).isTrue();
        assertThat(retry.order().getId()).isEqualTo(first.order().getId());
        assertThat(inventoryRepository.findByFlashSaleId(saleId).orElseThrow().getAvailableQuantity()).isEqualTo(9);
        assertThat(orderRepository.countByFlashSaleId(saleId)).isEqualTo(1);
    }

    @Test
    void recordSuccess_withoutTransaction_failsBecauseItIsMandatory() {
        assertThatThrownBy(() -> purchaseAttemptService.recordSuccess(new PlaceOrderRequest(1L, 1L, 1)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private Long createSale(Instant start, int quantity) {
        ProductEntity product = new ProductEntity();
        product.setName("Pixel 10");
        product.setPrice(new BigDecimal("59999.00"));
        product.setStock(100);
        ProductEntity savedProduct = productRepository.save(product);

        FlashSaleDTO input = new FlashSaleDTO();
        input.setProductId(savedProduct.getId());
        input.setSalePrice(new BigDecimal("49999.00"));
        input.setStartTime(start);
        input.setEndTime(Instant.now().plus(Duration.ofHours(2)));
        input.setPerUserLimit(5);
        input.setTotalQuantity(quantity);
        return flashSaleService.createFlashSale(input).getId();
    }
}
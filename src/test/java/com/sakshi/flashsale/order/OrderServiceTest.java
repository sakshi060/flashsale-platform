package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.sale.FlashSaleEntity;
import com.sakshi.flashsale.sale.InventoryEntity;
import com.sakshi.flashsale.sale.InventoryRepository;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private PurchaseAttemptService purchaseAttemptService;

    @InjectMocks
    private OrderService orderService;

    private final ProductEntity iphone = new ProductEntity(1L, "iPhone 17", "256GB",
            new BigDecimal("79999.00"), 500);

    @Test
    void placeOrder_whenLive_decrementsStockSavesOrderAndRecordsSuccess() {
        InventoryEntity inventory = inventoryFor(liveSale(), 10);
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventory));
        when(orderRepository.sumQuantityByFlashSaleIdAndUserId(10L, 7L)).thenReturn(0L);
        when(orderRepository.save(any(OrderEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderDTO result = orderService.placeOrder(new PlaceOrderRequest(10L, 7L, 2));

        assertThat(inventory.getAvailableQuantity()).isEqualTo(8);
        assertThat(result.getTotalAmount()).isEqualByComparingTo("139998.00");
        assertThat(result.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(purchaseAttemptService).recordSuccess(any());
    }

    @Test
    void placeOrder_whenSaleNotLive_recordsRejectionAndSavesNothing() {
        FlashSaleEntity upcoming = liveSale();
        upcoming.setStartTime(Instant.now().plus(Duration.ofHours(1)));
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(upcoming, 10)));

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderRequest(10L, 7L, 1)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Flash sale is not live");
        verify(purchaseAttemptService).recordRejection(any(), anyString());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_whenOverPerUserLimit_throwsConflict() {
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(liveSale(), 10)));
        when(orderRepository.sumQuantityByFlashSaleIdAndUserId(10L, 7L)).thenReturn(2L);

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderRequest(10L, 7L, 1)))
                .isInstanceOf(ConflictException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_whenNotEnoughStock_throwsConflictAndKeepsStock() {
        InventoryEntity inventory = inventoryFor(liveSale(), 1);
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventory));
        when(orderRepository.sumQuantityByFlashSaleIdAndUserId(10L, 7L)).thenReturn(0L);

        assertThatThrownBy(() -> orderService.placeOrder(new PlaceOrderRequest(10L, 7L, 2)))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Not enough stock left");
        assertThat(inventory.getAvailableQuantity()).isEqualTo(1);
    }

    private FlashSaleEntity liveSale() {
        Instant now = Instant.now();
        return new FlashSaleEntity(10L, iphone, new BigDecimal("69999.00"),
                now.minus(Duration.ofHours(1)), now.plus(Duration.ofHours(1)), 2);
    }

    private InventoryEntity inventoryFor(FlashSaleEntity sale, int available) {
        return new InventoryEntity(1L, sale, 100, available, 0L);
    }
}
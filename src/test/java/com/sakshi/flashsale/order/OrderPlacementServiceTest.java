package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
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
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class OrderPlacementServiceTest {

    private static final String KEY = "key-1";

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private PurchaseAttemptService purchaseAttemptService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private OrderPlacementService orderPlacementService;

    private final ProductEntity iphone = new ProductEntity(1L, "iPhone 17", "256GB",
            new BigDecimal("79999.00"), 500);

    @Test
    void placeOrder_whenLive_takesStockSavesOrderAndRecordsSuccess() {
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(liveSale())));
        when(inventoryRepository.decrementStock(10L, 2)).thenReturn(1);
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderRepository.sumQuantityByFlashSaleIdAndUserId(10L, 7L)).thenReturn(0L);
        when(orderRepository.save(any(OrderEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OrderDTO result = orderPlacementService.placeOrder(new PlaceOrderRequest(10L, 7L, 2), KEY);

        assertThat(result.getTotalAmount()).isEqualByComparingTo("139998.00");
        assertThat(result.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(purchaseAttemptService).recordSuccess(any());
    }

    @Test
    void placeOrder_savesTheIdempotencyKeyOnTheOrder() {
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(liveSale())));
        when(inventoryRepository.decrementStock(10L, 1)).thenReturn(1);
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderRepository.sumQuantityByFlashSaleIdAndUserId(10L, 7L)).thenReturn(0L);
        when(orderRepository.save(any(OrderEntity.class))).thenAnswer(invocation -> {
            OrderEntity order = invocation.getArgument(0);
            assertThat(order.getIdempotencyKey()).isEqualTo(KEY);     // checked at the moment of saving
            return order;
        });

        orderPlacementService.placeOrder(new PlaceOrderRequest(10L, 7L, 1), KEY);

        verify(orderRepository).save(any(OrderEntity.class));
    }

    @Test
    void placeOrder_whenSaleNotLive_neverTouchesStock() {
        FlashSaleEntity upcoming = liveSale();
        upcoming.setStartTime(Instant.now().plus(Duration.ofHours(1)));
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(upcoming)));

        assertThatThrownBy(() -> orderPlacementService.placeOrder(new PlaceOrderRequest(10L, 7L, 1), KEY))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Flash sale is not live");
        verify(inventoryRepository, never()).decrementStock(anyLong(), anyInt());
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_whenNoStockLeft_throwsConflict() {
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(liveSale())));
        when(inventoryRepository.decrementStock(10L, 2)).thenReturn(0);

        assertThatThrownBy(() -> orderPlacementService.placeOrder(new PlaceOrderRequest(10L, 7L, 2), KEY))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Not enough stock left");
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_whenParallelRetryAlreadyWon_throwsReplayAfterTakingLock() {
        OrderEntity existing = new OrderEntity();
        existing.setId(99L);
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(liveSale())));
        when(inventoryRepository.decrementStock(10L, 1)).thenReturn(1);
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> orderPlacementService.placeOrder(new PlaceOrderRequest(10L, 7L, 1), KEY))
                .isInstanceOf(IdempotentReplayException.class);
        verify(orderRepository, never()).save(any());
    }

    @Test
    void placeOrder_whenOverPerUserLimit_throwsConflict() {
        when(inventoryRepository.findByFlashSaleId(10L)).thenReturn(Optional.of(inventoryFor(liveSale())));
        when(inventoryRepository.decrementStock(10L, 1)).thenReturn(1);
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderRepository.sumQuantityByFlashSaleIdAndUserId(10L, 7L)).thenReturn(2L);

        assertThatThrownBy(() -> orderPlacementService.placeOrder(new PlaceOrderRequest(10L, 7L, 1), KEY))
                .isInstanceOf(ConflictException.class);
        verify(orderRepository, never()).save(any());
    }

    private FlashSaleEntity liveSale() {
        Instant now = Instant.now();
        return new FlashSaleEntity(10L, iphone, new BigDecimal("69999.00"),
                now.minus(Duration.ofHours(1)), now.plus(Duration.ofHours(1)), 2);
    }

    private InventoryEntity inventoryFor(FlashSaleEntity sale) {
        return new InventoryEntity(1L, sale, 100, 100, 0L);
    }
}
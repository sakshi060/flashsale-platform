package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakshi.flashsale.exceptions.ConflictException;
import com.sakshi.flashsale.exceptions.ResourceNotFoundException;
import com.sakshi.flashsale.product.ProductEntity;
import com.sakshi.flashsale.sale.FlashSaleEntity;
import com.sakshi.flashsale.stock.StockGate;
import com.sakshi.flashsale.stock.StockReservation;
import com.sakshi.flashsale.user.Role;
import com.sakshi.flashsale.user.UserEntity;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final String KEY = "key-1";

    @Mock
    private OrderPlacementService orderPlacementService;

    @Mock
    private OrderMetrics orderMetrics;

    @Mock
    private PurchaseAttemptService purchaseAttemptService;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private StockGate stockGate;

    @InjectMocks
    private OrderService orderService;

    private final PlaceOrderRequest request = new PlaceOrderRequest(10L, 7L, 1);

    // Most tests are about OrderService's own logic, so the gate stays out of the way.
    // lenient: some tests (replays) never reach the gate, and strict Mockito would flag the unused stub.
    @BeforeEach
    void gateLetsEverythingThrough() {
        lenient().when(stockGate.reserve(anyLong(), anyInt())).thenReturn(StockReservation.BYPASSED);
    }

    @Test
    void placeOrder_firstTime_placesOrderAndIsNotReplay() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderPlacementService.placeOrder(request, KEY)).thenReturn(new OrderDTO());

        PlaceOrderResult result = orderService.placeOrder(request, KEY);

        assertThat(result.replayed()).isFalse();
        verify(purchaseAttemptService, never()).recordRejection(any(), anyString());
    }

    @Test
    void placeOrder_retryWithSameKey_returnsOldOrderWithoutPlacing() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY))
                .thenReturn(Optional.of(existingOrder(10L, 1)));

        PlaceOrderResult result = orderService.placeOrder(request, KEY);

        assertThat(result.replayed()).isTrue();
        assertThat(result.order().getId()).isEqualTo(99L);
        verify(orderPlacementService, never()).placeOrder(any(), anyString());
    }

    @Test
    void placeOrder_sameKeyDifferentRequest_throwsConflict() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY))
                .thenReturn(Optional.of(existingOrder(10L, 2)));    // earlier order had quantity 2

        assertThatThrownBy(() -> orderService.placeOrder(request, KEY))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Idempotency key was already used for a different order");
        verify(orderPlacementService, never()).placeOrder(any(), anyString());
    }

    @Test
    void placeOrder_parallelRetryWonUnderLock_returnsWinnersOrder() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderPlacementService.placeOrder(request, KEY)).thenThrow(new IdempotentReplayException(99L));
        when(orderRepository.findWithSaleById(99L)).thenReturn(Optional.of(existingOrder(10L, 1)));

        PlaceOrderResult result = orderService.placeOrder(request, KEY);

        assertThat(result.replayed()).isTrue();
        assertThat(result.order().getId()).isEqualTo(99L);
        verify(purchaseAttemptService, never()).recordRejection(any(), anyString());
    }

    @Test
    void placeOrder_whenRejected_recordsRejectionAndRethrows() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderPlacementService.placeOrder(request, KEY))
                .thenThrow(new ConflictException("Not enough stock left"));

        assertThatThrownBy(() -> orderService.placeOrder(request, KEY))
                .isInstanceOf(ConflictException.class);
        verify(purchaseAttemptService).recordRejection(request, "Not enough stock left");
    }

    @Test
    void placeOrder_whenUnexpectedError_doesNotRecordItAsRejection() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderPlacementService.placeOrder(request, KEY)).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> orderService.placeOrder(request, KEY))
                .isInstanceOf(IllegalStateException.class);
        verify(purchaseAttemptService, never()).recordRejection(any(), anyString());
    }

    @Test
    void placeOrder_gateSaysSoldOut_neverReachesTheDatabase() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(stockGate.reserve(10L, 1)).thenReturn(StockReservation.SOLD_OUT);

        assertThatThrownBy(() -> orderService.placeOrder(request, KEY))
                .isInstanceOf(OrderRejectedException.class)
                .extracting(e -> ((OrderRejectedException) e).getReason())
                .isEqualTo(RejectionReason.SOLD_OUT_AT_GATE);
        verify(orderPlacementService, never()).placeOrder(any(), anyString());
        verify(purchaseAttemptService, never()).recordRejection(any(), anyString());   // no audit row: keeps load off the DB
    }

    @Test
    void placeOrder_gateReservedButDatabaseRefused_givesTheUnitBack() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(stockGate.reserve(10L, 1)).thenReturn(StockReservation.RESERVED);
        when(orderPlacementService.placeOrder(request, KEY))
                .thenThrow(new OrderRejectedException(RejectionReason.USER_LIMIT, "Per-user limit is 1"));

        assertThatThrownBy(() -> orderService.placeOrder(request, KEY))
                .isInstanceOf(OrderRejectedException.class);
        verify(stockGate).release(10L, 1);
    }

    @Test
    void placeOrder_gateBypassedAndDatabaseRefused_releasesNothing() {
        when(orderRepository.findWithSaleByUserIdAndIdempotencyKey(7L, KEY)).thenReturn(Optional.empty());
        when(orderPlacementService.placeOrder(request, KEY))
                .thenThrow(new OrderRejectedException(RejectionReason.SOLD_OUT, "Not enough stock left"));

        assertThatThrownBy(() -> orderService.placeOrder(request, KEY))
                .isInstanceOf(OrderRejectedException.class);
        verify(stockGate, never()).release(anyLong(), anyInt());      // nothing was held, so nothing to return
    }

    // An order as the repository would return it: sale and product already loaded
    private OrderEntity existingOrder(Long flashSaleId, int quantity) {
        ProductEntity product = new ProductEntity(1L, "iPhone 17", "256GB", new BigDecimal("79999.00"), 500);
        FlashSaleEntity sale = new FlashSaleEntity();
        sale.setId(flashSaleId);
        sale.setProduct(product);

        OrderEntity order = new OrderEntity();
        order.setId(99L);
        order.setFlashSale(sale);
        order.setUserId(7L);
        order.setQuantity(quantity);
        order.setStatus(OrderStatus.CONFIRMED);
        order.setIdempotencyKey(KEY);
        return order;
    }

    @Test
    void getOrderForUser_owner_seesOrder() {
        when(orderRepository.findWithSaleById(99L)).thenReturn(Optional.of(existingOrder(10L, 1)));
        UserEntity owner = new UserEntity(7L, "owner@test.com", "hash", "Owner", Role.USER);

        OrderDTO result = orderService.getOrderForUser(99L, owner);

        assertThat(result.getId()).isEqualTo(99L);
    }

    @Test
    void getOrderForUser_otherUser_gets404NotTheOrder() {
        when(orderRepository.findWithSaleById(99L)).thenReturn(Optional.of(existingOrder(10L, 1)));
        UserEntity stranger = new UserEntity(8L, "stranger@test.com", "hash", "Stranger", Role.USER);

        assertThatThrownBy(() -> orderService.getOrderForUser(99L, stranger))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
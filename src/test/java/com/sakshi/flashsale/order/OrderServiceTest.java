package com.sakshi.flashsale.order;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sakshi.flashsale.exceptions.ConflictException;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderPlacementService orderPlacementService;

    @Mock
    private PurchaseAttemptService purchaseAttemptService;

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private OrderService orderService;

    private final PlaceOrderRequest request = new PlaceOrderRequest(10L, 7L, 1);

    @Test
    void placeOrder_whenRejected_recordsRejectionAndRethrows() {
        when(orderPlacementService.placeOrder(request)).thenThrow(new ConflictException("Not enough stock left"));

        assertThatThrownBy(() -> orderService.placeOrder(request))
                .isInstanceOf(ConflictException.class);
        verify(purchaseAttemptService).recordRejection(request, "Not enough stock left");
    }

    @Test
    void placeOrder_whenSuccessful_recordsNoRejection() {
        when(orderPlacementService.placeOrder(request)).thenReturn(new OrderDTO());

        orderService.placeOrder(request);

        verify(purchaseAttemptService, never()).recordRejection(any(), anyString());
    }

    @Test
    void placeOrder_whenUnexpectedError_doesNotRecordItAsRejection() {
        when(orderPlacementService.placeOrder(request)).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> orderService.placeOrder(request))
                .isInstanceOf(IllegalStateException.class);
        verify(purchaseAttemptService, never()).recordRejection(eq(request), anyString());
    }
}
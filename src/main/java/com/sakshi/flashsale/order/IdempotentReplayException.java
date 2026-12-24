package com.sakshi.flashsale.order;

// Thrown inside the order transaction when a parallel retry already created the order;
// throwing it rolls back our stock decrement
public class IdempotentReplayException extends RuntimeException {

    private final Long orderId;

    public IdempotentReplayException(Long orderId) {
        super("Order already placed with this idempotency key: " + orderId);
        this.orderId = orderId;
    }

    public Long getOrderId() {
        return orderId;
    }
}
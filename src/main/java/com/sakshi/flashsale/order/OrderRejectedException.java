package com.sakshi.flashsale.order;

import com.sakshi.flashsale.exceptions.ConflictException;

// Still a ConflictException (409, caught by the orchestrator), now carrying a reason code for metrics
public class OrderRejectedException extends ConflictException {

    private final RejectionReason reason;

    public OrderRejectedException(RejectionReason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public RejectionReason getReason() {
        return reason;
    }
}
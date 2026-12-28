package com.sakshi.flashsale.order;

// A small, fixed set of reasons: safe to use as a metric tag (messages contain numbers, so they are not)
public enum RejectionReason {
    NOT_LIVE,
    SOLD_OUT,
    USER_LIMIT,
    KEY_REUSED;

    public String tag() {
        return name().toLowerCase();
    }
}
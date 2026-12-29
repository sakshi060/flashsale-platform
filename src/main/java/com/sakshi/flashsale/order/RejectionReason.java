package com.sakshi.flashsale.order;

// A small, fixed set of reasons: safe to use as a metric tag (messages contain numbers, so they are not)
public enum RejectionReason {
    NOT_LIVE,
    SOLD_OUT,
    SOLD_OUT_AT_GATE,       // refused by Redis before the database was touched
    USER_LIMIT,
    KEY_REUSED;


    public String tag() {
        return name().toLowerCase();
    }
}
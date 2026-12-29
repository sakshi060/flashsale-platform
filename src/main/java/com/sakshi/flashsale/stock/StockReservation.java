package com.sakshi.flashsale.stock;

// What the Redis gate decided before the database is touched
public enum StockReservation {
    RESERVED,       // units held in Redis; the DB transaction must confirm or we give them back
    SOLD_OUT,       // Redis says not enough: answer 409 without touching the database
    BYPASSED        // gate off, Redis down or sale unknown: let the database decide
}
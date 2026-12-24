package com.sakshi.flashsale.order;

// What the service hands back: the order, and whether it was a replay of an earlier request
public record PlaceOrderResult(OrderDTO order, boolean replayed) {
}
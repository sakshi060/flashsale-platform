package com.sakshi.flashsale.order;

import java.math.BigDecimal;

// Plain values, not entities: listeners may run on another thread after the Hibernate session is closed
public record OrderPlacedEvent(Long orderId, Long userId, Long flashSaleId, int quantity, BigDecimal totalAmount) {
}
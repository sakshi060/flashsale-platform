package com.sakshi.flashsale.order;

import java.math.BigDecimal;
import java.util.UUID;

// Plain values, not entities: it is turned into JSON and read back by a consumer in another thread or service.
// eventId is the consumer's dedup key: the same event delivered twice carries the same id.
public record OrderPlacedEvent(UUID eventId, Long orderId, Long userId, Long flashSaleId, int quantity,
                               BigDecimal totalAmount) {
}
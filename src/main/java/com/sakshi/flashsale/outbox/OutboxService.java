package com.sakshi.flashsale.outbox;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.order.OrderPlacedEvent;

import tools.jackson.databind.json.JsonMapper;

@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final JsonMapper jsonMapper;

    public OutboxService(OutboxEventRepository outboxEventRepository, JsonMapper jsonMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.jsonMapper = jsonMapper;
    }

    // MANDATORY: refuses to run without a caller's transaction, because an outbox row written
    // in its own transaction would bring back the dual-write problem
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(OrderPlacedEvent event) {
        outboxEventRepository.save(new OutboxEventEntity(event.eventId(), event.orderId(), "OrderPlaced",
                jsonMapper.writeValueAsString(event), Instant.now()));
    }
}
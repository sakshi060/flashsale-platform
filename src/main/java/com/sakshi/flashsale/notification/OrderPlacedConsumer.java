package com.sakshi.flashsale.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.sakshi.flashsale.order.OrderPlacedEvent;
import com.sakshi.flashsale.outbox.KafkaTopics;

import tools.jackson.databind.json.JsonMapper;

@Component
public class OrderPlacedConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderPlacedConsumer.class);

    private final ProcessedEventRepository processedEventRepository;
    private final ConfirmationSender confirmationSender;
    private final JsonMapper jsonMapper;

    public OrderPlacedConsumer(ProcessedEventRepository processedEventRepository,
                               ConfirmationSender confirmationSender, JsonMapper jsonMapper) {
        this.processedEventRepository = processedEventRepository;
        this.confirmationSender = confirmationSender;
        this.jsonMapper = jsonMapper;
    }

    // Transactional: if sending throws, the dedup row rolls back too, so the retry is not skipped
    @KafkaListener(topics = KafkaTopics.ORDER_PLACED, groupId = "notification")
    @Transactional
    public void onOrderPlaced(String payload) {
        OrderPlacedEvent event = jsonMapper.readValue(payload, OrderPlacedEvent.class);
        if (processedEventRepository.markProcessed(event.eventId()) == 0) {
            log.info("Skipping duplicate event {} for order {}", event.eventId(), event.orderId());
            return;
        }
        confirmationSender.send(event);
    }
}
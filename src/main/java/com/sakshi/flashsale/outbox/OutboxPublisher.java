package com.sakshi.flashsale.outbox;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;

// Moves committed events from the outbox table to Kafka. At-least-once: a crash between send and
// markPublished sends that event again on the next run, so consumers must skip duplicates.
@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisher(OutboxEventRepository outboxEventRepository, KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    // ShedLock: with three pods, only one publishes at a time, so events are not sent three times
    @Scheduled(fixedDelayString = "${outbox.poll-interval-ms:1000}")
    @SchedulerLock(name = "publishOutbox", lockAtMostFor = "PT1M")
    public void publishPending() {
        List<OutboxEventEntity> batch = outboxEventRepository.findTop100ByPublishedAtIsNullOrderByIdAsc();
        for (OutboxEventEntity event : batch) {
            try {
                // get(): wait for Kafka's acknowledgement before marking the row as sent
                kafkaTemplate.send(KafkaTopics.ORDER_PLACED, event.getAggregateId().toString(), event.getPayload())
                        .get(10, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                // stop the batch so later events don't overtake this one; the next run retries it
                log.warn("Outbox event {} not sent yet, will retry: {}", event.getEventId(), exception.getMessage());
                return;
            }
            event.markPublished(Instant.now());
            outboxEventRepository.save(event);
        }
    }
}
package com.sakshi.flashsale.outbox;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// One event waiting to go to Kafka; publishedAt stays null until Kafka has confirmed it
@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)      // JPA needs it; nobody else should use it
public class OutboxEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private UUID eventId;

    @Column(nullable = false)
    private Long aggregateId;           // the order id; also the Kafka key, so one order's events stay in order

    @Column(nullable = false, length = 64)
    private String eventType;

    @Column(nullable = false, length = 2000)
    private String payload;             // the event as JSON

    @Column(nullable = false)
    private Instant createdAt;

    private Instant publishedAt;

    public OutboxEventEntity(UUID eventId, Long aggregateId, String eventType, String payload, Instant createdAt) {
        this.eventId = eventId;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.createdAt = createdAt;
    }

    public void markPublished(Instant when) {
        this.publishedAt = when;
    }
}
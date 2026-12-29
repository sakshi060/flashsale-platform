package com.sakshi.flashsale.notification;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEventEntity, UUID> {

    // 1 = first time we see this event, 0 = already handled. One atomic statement, so two
    // consumers racing on the same event can't both get 1.
    @Modifying
    @Query(value = "INSERT INTO processed_events (event_id, processed_at) VALUES (:eventId, now()) "
            + "ON CONFLICT (event_id) DO NOTHING", nativeQuery = true)
    int markProcessed(@Param("eventId") UUID eventId);
}
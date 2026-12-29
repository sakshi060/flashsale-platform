package com.sakshi.flashsale.outbox;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OutboxEventRepository extends JpaRepository<OutboxEventEntity, Long> {

    // Oldest first, a bounded batch: served by the partial index on unsent rows
    List<OutboxEventEntity> findTop100ByPublishedAtIsNullOrderByIdAsc();
}
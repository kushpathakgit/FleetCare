package com.fleetcare.messaging.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

    boolean existsByEventIdAndConsumerName(UUID eventId, String consumerName);

    /**
     * Atomic insert-if-absent using PostgreSQL ON CONFLICT DO NOTHING.
     * Returns 1 if this consumer claimed the event, 0 if it was already processed.
     */
    @Modifying
    @Query(value = """
            INSERT INTO processed_events (id, event_id, consumer_name, event_type, processed_at)
            VALUES (gen_random_uuid(), :eventId, :consumerName, :eventType, NOW())
            ON CONFLICT (event_id, consumer_name) DO NOTHING
            """, nativeQuery = true)
    int tryClaim(@Param("eventId") UUID eventId,
                 @Param("consumerName") String consumerName,
                 @Param("eventType") String eventType);
}

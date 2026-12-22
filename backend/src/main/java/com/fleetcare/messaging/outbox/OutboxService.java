package com.fleetcare.messaging.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetcare.messaging.events.DomainEventEnvelope;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Persists domain events into outbox_events inside the caller's PostgreSQL transaction.
 * Guarantees atomicity between business state mutations and event scheduling.
 */
@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent enqueue(UUID organizationId, String aggregateType, UUID aggregateId,
                               String eventType, String topic, Map<String, Object> data) {
        UUID eventId = UUID.randomUUID();
        DomainEventEnvelope envelope = new DomainEventEnvelope(
                eventId, eventType, organizationId, aggregateType, aggregateId, Instant.now(), data
        );
        try {
            String payloadJson = objectMapper.writeValueAsString(envelope);
            String messageKey = organizationId + ":" + aggregateId;
            return outboxEventRepository.save(new OutboxEvent(
                    eventId, organizationId, aggregateType, aggregateId, eventType, topic, messageKey, payloadJson
            ));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload for " + eventType, ex);
        }
    }
}

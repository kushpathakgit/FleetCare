package com.fleetcare.messaging.events;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record DomainEventEnvelope(
        UUID eventId,
        String eventType,
        UUID organizationId,
        String aggregateType,
        UUID aggregateId,
        Instant occurredAt,
        Map<String, Object> data
) {
}

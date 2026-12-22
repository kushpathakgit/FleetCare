package com.fleetcare.messaging.idempotency;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Provides consumer-side idempotency for at-least-once Kafka delivery.
 * Both the idempotency claim row and the consumer's database side effects commit atomically.
 */
@Service
public class IdempotentEventExecutor {

    private static final Logger log = LoggerFactory.getLogger(IdempotentEventExecutor.class);

    private final ProcessedEventRepository processedEventRepository;

    public IdempotentEventExecutor(ProcessedEventRepository processedEventRepository) {
        this.processedEventRepository = processedEventRepository;
    }

    @Transactional
    public boolean executeOnce(UUID eventId, String consumerName, String eventType, Runnable action) {
        int claimed = processedEventRepository.tryClaim(eventId, consumerName, eventType);
        if (claimed == 0) {
            log.info("Duplicate Kafka event skipped: eventId={}, consumer={}, type={}", eventId, consumerName, eventType);
            return false;
        }
        action.run();
        return true;
    }
}

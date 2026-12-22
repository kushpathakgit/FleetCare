package com.fleetcare.messaging.outbox;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Background relay that polls pending outbox_events using FOR UPDATE SKIP LOCKED
 * and publishes them to Apache Kafka. Safe to run across multiple backend replicas.
 */
@Component
@ConditionalOnProperty(name = "fleetcare.kafka.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate transactionTemplate;
    private final int batchSize;
    private final int maxRetries;
    private final Counter publishedCounter;
    private final Counter failedCounter;

    public OutboxPublisher(OutboxEventRepository outboxEventRepository,
                           KafkaTemplate<String, String> kafkaTemplate,
                           TransactionTemplate transactionTemplate,
                           MeterRegistry meterRegistry,
                           @Value("${fleetcare.kafka.outbox.batch-size:25}") int batchSize,
                           @Value("${fleetcare.kafka.outbox.max-retries:5}") int maxRetries) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.transactionTemplate = transactionTemplate;
        this.batchSize = batchSize;
        this.maxRetries = maxRetries;
        this.publishedCounter = Counter.builder("fleetcare.outbox.events").tag("outcome", "published").register(meterRegistry);
        this.failedCounter = Counter.builder("fleetcare.outbox.events").tag("outcome", "failed").register(meterRegistry);
        Gauge.builder("fleetcare.outbox.backlog", outboxEventRepository, repo -> {
            try {
                return repo.countByStatus(OutboxStatus.PENDING);
            } catch (Exception ex) {
                return -1;
            }
        }).description("Number of pending outbox events awaiting Kafka publishing").register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${fleetcare.kafka.outbox.poll-interval-ms:2000}")
    public void pollAndPublish() {
        Integer processed = transactionTemplate.execute(status -> publishBatch());
        if (processed != null && processed > 0) {
            log.debug("Outbox publisher processed {} event(s)", processed);
        }
    }

    public int publishBatch() {
        List<OutboxEvent> batch = outboxEventRepository.findBatchForPublishing(Instant.now(), batchSize);
        int publishedCount = 0;

        for (OutboxEvent event : batch) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getMessageKey(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
                event.markPublished();
                publishedCounter.increment();
                publishedCount++;
            } catch (Exception ex) {
                event.recordFailure(ex.getMessage(), maxRetries);
                failedCounter.increment();
                log.warn("Failed to publish outbox event id={} type={} retry={}/{}: {}",
                        event.getId(), event.getEventType(), event.getRetryCount(), maxRetries, ex.getMessage());
            }
            outboxEventRepository.save(event);
        }
        return publishedCount;
    }
}

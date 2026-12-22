package com.fleetcare.unit;

import com.fleetcare.messaging.outbox.OutboxEvent;
import com.fleetcare.messaging.outbox.OutboxEventRepository;
import com.fleetcare.messaging.outbox.OutboxPublisher;
import com.fleetcare.messaging.outbox.OutboxStatus;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxPublisherResilienceTest {

    @Test
    @SuppressWarnings("unchecked")
    void recordsBackoffOnKafkaOutageAndPublishesOnRecovery() {
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), UUID.randomUUID(), "WORK_ORDER", UUID.randomUUID(),
                "WORK_ORDER_COMPLETED", "fleetcare.work-orders", "org:wo", "{\"ok\":true}"
        );

        OutboxEventRepository repo = mock(OutboxEventRepository.class);
        when(repo.findBatchForPublishing(any(), anyInt())).thenReturn(List.of(event));

        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("Broker unavailable"));
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(failedFuture)
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        OutboxPublisher publisher = new OutboxPublisher(
                repo, kafka, mock(TransactionTemplate.class), new SimpleMeterRegistry(), 10, 3
        );

        // Attempt 1: Kafka down -> remains PENDING with incremented retry count
        assertEquals(0, publisher.publishBatch());
        assertEquals(OutboxStatus.PENDING, event.getStatus());
        assertEquals(1, event.getRetryCount());
        assertNotNull(event.getLastError());

        // Attempt 2: Kafka recovers -> marked PUBLISHED
        assertEquals(1, publisher.publishBatch());
        assertEquals(OutboxStatus.PUBLISHED, event.getStatus());
        assertNotNull(event.getPublishedAt());
        assertNull(event.getLastError());
    }

    @Test
    @SuppressWarnings("unchecked")
    void marksEventFailedAfterMaxRetries() {
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), UUID.randomUUID(), "WORK_ORDER", UUID.randomUUID(),
                "WORK_ORDER_CREATED", "fleetcare.work-orders", "org:wo", "{}"
        );
        event.recordFailure("err1", 2);
        assertEquals(OutboxStatus.PENDING, event.getStatus());

        event.recordFailure("err2", 2);
        assertEquals(OutboxStatus.FAILED, event.getStatus());
    }
}

package com.fleetcare.messaging.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetcare.ai.ingestion.DocumentIngestionService;
import com.fleetcare.analytics.DashboardCacheService;
import com.fleetcare.messaging.events.DomainEventEnvelope;
import com.fleetcare.messaging.events.DomainEventTypes;
import com.fleetcare.messaging.idempotency.IdempotentEventExecutor;
import com.fleetcare.notification.Notification;
import com.fleetcare.notification.NotificationRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Kafka event consumers with consumer-side idempotency.
 * Because Kafka guarantees at-least-once delivery, each consumer claims (event_id, consumer_name)
 * atomically inside the same PostgreSQL transaction as its side effects.
 */
@Component
public class FleetCareEventConsumers {

    private static final Logger log = LoggerFactory.getLogger(FleetCareEventConsumers.class);

    private final ObjectMapper objectMapper;
    private final IdempotentEventExecutor idempotentExecutor;
    private final NotificationRepository notificationRepository;
    private final DashboardCacheService dashboardCacheService;
    private final DocumentIngestionService documentIngestionService;
    private final Counter consumedCounter;
    private final Counter consumerErrorCounter;

    public FleetCareEventConsumers(ObjectMapper objectMapper,
                                   IdempotentEventExecutor idempotentExecutor,
                                   NotificationRepository notificationRepository,
                                   DashboardCacheService dashboardCacheService,
                                   DocumentIngestionService documentIngestionService,
                                   MeterRegistry meterRegistry) {
        this.objectMapper = objectMapper;
        this.idempotentExecutor = idempotentExecutor;
        this.notificationRepository = notificationRepository;
        this.dashboardCacheService = dashboardCacheService;
        this.documentIngestionService = documentIngestionService;
        this.consumedCounter = Counter.builder("fleetcare.kafka.consumer.events")
                .tag("outcome", "processed").register(meterRegistry);
        this.consumerErrorCounter = Counter.builder("fleetcare.kafka.consumer.events")
                .tag("outcome", "failed").register(meterRegistry);
    }

    @KafkaListener(topics = "${fleetcare.kafka.topics.work-orders:fleetcare.work-orders}", groupId = "fleetcare-notifications")
    public void onWorkOrderEvent(String message) {
        DomainEventEnvelope event = parse(message);
        try {
            boolean executed = idempotentExecutor.executeOnce(
                    event.eventId(),
                    "work-order-notification-consumer",
                    event.eventType(),
                    () -> handleWorkOrderEvent(event)
            );
            if (executed) {
                consumedCounter.increment();
            }
        } catch (Exception ex) {
            consumerErrorCounter.increment();
            throw ex;
        }
    }

    @KafkaListener(topics = "${fleetcare.kafka.topics.maintenance:fleetcare.maintenance}", groupId = "fleetcare-maintenance")
    public void onMaintenanceEvent(String message) {
        DomainEventEnvelope event = parse(message);
        try {
            boolean executed = idempotentExecutor.executeOnce(
                    event.eventId(),
                    "maintenance-notification-consumer",
                    event.eventType(),
                    () -> handleMaintenanceEvent(event)
            );
            if (executed) {
                consumedCounter.increment();
            }
        } catch (Exception ex) {
            consumerErrorCounter.increment();
            throw ex;
        }
    }

    @KafkaListener(topics = "${fleetcare.kafka.topics.documents:fleetcare.documents}", groupId = "fleetcare-ingestion")
    public void onDocumentEvent(String message) {
        DomainEventEnvelope event = parse(message);
        try {
            boolean executed = idempotentExecutor.executeOnce(
                    event.eventId(),
                    "document-ingestion-consumer",
                    event.eventType(),
                    () -> handleDocumentEvent(event)
            );
            if (executed) {
                consumedCounter.increment();
            }
        } catch (Exception ex) {
            consumerErrorCounter.increment();
            throw ex;
        }
    }

    void handleWorkOrderEvent(DomainEventEnvelope event) {
        Map<String, Object> data = event.data() == null ? Map.of() : event.data();
        String woNumber = String.valueOf(data.getOrDefault("workOrderNumber", "N/A"));
        String regNo = String.valueOf(data.getOrDefault("vehicleRegistration", "vehicle"));

        if (DomainEventTypes.WORK_ORDER_CREATED.equals(event.eventType())) {
            notificationRepository.save(new Notification(
                    event.organizationId(), null, event.eventType(),
                    "Work order created: " + woNumber,
                    "New work order created for " + regNo + ": " + data.getOrDefault("title", ""),
                    "WORK_ORDER", event.aggregateId()
            ));
            dashboardCacheService.evict(event.organizationId());
        } else if (DomainEventTypes.WORK_ORDER_COMPLETED.equals(event.eventType())) {
            notificationRepository.save(new Notification(
                    event.organizationId(), null, event.eventType(),
                    "Work order completed: " + woNumber,
                    "Service completed for " + regNo + " at " + data.getOrDefault("odometerKm", "?") + " km.",
                    "WORK_ORDER", event.aggregateId()
            ));
            dashboardCacheService.evict(event.organizationId());
        }
    }

    void handleMaintenanceEvent(DomainEventEnvelope event) {
        Map<String, Object> data = event.data() == null ? Map.of() : event.data();
        String regNo = String.valueOf(data.getOrDefault("vehicleRegistration", "vehicle"));

        if (DomainEventTypes.MAINTENANCE_DUE.equals(event.eventType())) {
            String planName = String.valueOf(data.getOrDefault("planName", "Maintenance plan"));
            String status = String.valueOf(data.getOrDefault("status", "DUE"));
            notificationRepository.save(new Notification(
                    event.organizationId(), null, event.eventType(),
                    "Maintenance " + status + ": " + regNo,
                    planName + " is " + status + " for vehicle " + regNo + ".",
                    "MAINTENANCE_PLAN", event.aggregateId()
            ));
            dashboardCacheService.evict(event.organizationId());
        } else if (DomainEventTypes.INSPECTION_SUBMITTED.equals(event.eventType())) {
            String condition = String.valueOf(data.getOrDefault("overallCondition", "UNKNOWN"));
            notificationRepository.save(new Notification(
                    event.organizationId(), null, event.eventType(),
                    "Inspection submitted: " + regNo,
                    "Vehicle condition reported as " + condition + " with "
                            + data.getOrDefault("defectCount", 0) + " defect(s).",
                    "INSPECTION", event.aggregateId()
            ));
        }
    }

    void handleDocumentEvent(DomainEventEnvelope event) {
        if (DomainEventTypes.DOCUMENT_UPLOADED.equals(event.eventType())) {
            documentIngestionService.ingestDocument(event.organizationId(), event.aggregateId());
            log.info("Handled DOCUMENT_UPLOADED ingestion event id={} doc={}", event.eventId(), event.aggregateId());
        }
    }

    private DomainEventEnvelope parse(String message) {
        try {
            return objectMapper.readValue(message, DomainEventEnvelope.class);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Failed to deserialize Kafka event payload", ex);
        }
    }
}

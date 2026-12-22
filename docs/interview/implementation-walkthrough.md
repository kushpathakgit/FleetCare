# FleetCare — Implementation Walkthrough

Use this guide to open the repo and trace every major request end-to-end.

## Flow 1: Complete Work Order (Full End-to-End Trace)
```text
POST /api/v1/work-orders/{id}/complete
    ↓
WorkOrderController.complete(id, request)
    ↓
WorkOrderService.complete(id, request)              [@Transactional]
    ├── TenantContext.currentOrgId()                [JWT + live DB membership]
    ├── WorkOrderRepository.findByIdAndOrganizationId(id, orgId)
    ├── checkVersion(wo, request.version())         [optimistic lock check]
    ├── WorkOrderStateMachine.validateTransition(IN_PROGRESS, COMPLETED)
    ├── VehicleRepository.findByIdAndOrganizationIdForUpdate(vehicleId, orgId)
    ├── WorkOrderPartRepository.findByOrganizationIdAndWorkOrderId...()
    ├── WorkOrderRepository.save(wo)                [status=COMPLETED]
    ├── MaintenanceRecordRepository.save(record)    [immutable history]
    ├── VehicleRepository.save(vehicle)             [lastServiceDate/Km, ACTIVE]
    ├── VehicleMaintenanceStateRepository.save(...) [resets due cycle to OK]
    ├── OutboxService.enqueue(...)                  [Propagation.MANDATORY]
    │     └── OutboxEventRepository.save(event)     [status=PENDING]
    ├── AuditService.record(...)                    [audit_logs]
    └── TransactionSynchronization.afterCommit()
          └── DashboardCacheService.evict(orgId)    [Redis DEL]
    ↓ (PostgreSQL COMMIT)
OutboxPublisher.pollAndPublish()                    [every 2s, FOR UPDATE SKIP LOCKED]
    ├── OutboxEventRepository.findBatchForPublishing(now, 25)
    ├── KafkaTemplate.send("fleetcare.work-orders", "orgId:woId", json).get(5s)
    └── OutboxEvent.markPublished() → save()
    ↓ (Apache Kafka)
FleetCareEventConsumers.onWorkOrderEvent(message)   [group: fleetcare-notifications]
    └── IdempotentEventExecutor.executeOnce(eventId, "work-order-notification-consumer", type, action)
          ├── ProcessedEventRepository.tryClaim(...) [INSERT ... ON CONFLICT DO NOTHING]
          ├── NotificationRepository.save(...)       [PostgreSQL]
          └── DashboardCacheService.evict(orgId)     [Redis DEL]
```

## Flow 2: Preventive Maintenance Scheduling
```text
Hourly @Scheduled MaintenanceScheduler.runScheduledChecks()
  OR POST /api/v1/maintenance/check → MaintenanceController.triggerCheck()
    ↓
MaintenanceEngineService.runCheckForOrganization(orgId, actorId, today)
    ├── MaintenancePlanRepository.findByOrganizationIdAndActiveTrue(orgId)
    ├── VehicleRepository.findByOrganizationIdAndCategoryIgnoreCaseAndStatusNot(...)
    ├── MaintenanceDueCalculator.evaluate(...)      [time vs mileage, most severe wins]
    ├── VehicleMaintenanceStateRepository.save(state)
    ├── MaintenanceDueCalculator.buildOccurrenceKey(...)
    ├── WorkOrderService.createInternal(...)        [unique partial index prevents duplicates]
    └── OutboxService.enqueue(..., MAINTENANCE_DUE, "fleetcare.maintenance", ...)
```

## Flow 3: Document Upload → RAG Ingestion
```text
POST /api/v1/documents (multipart PDF, category=MANUAL)
    ↓
DocumentController.upload(...)
    ↓
DocumentService.upload(...)
    ├── Validates MIME type & vehicle org ownership
    ├── DocumentStorageProvider.store(orgId/uuid_name, ...) [Local FS or S3]
    ├── DocumentRepository.save(doc)                [ingestion_status=PENDING]
    └── OutboxService.enqueue(..., DOCUMENT_UPLOADED, "fleetcare.documents", ...)
    ↓
OutboxPublisher → Kafka → FleetCareEventConsumers.onDocumentEvent()
    ↓
IdempotentEventExecutor.executeOnce(eventId, "document-ingestion-consumer", ...)
    ↓
DocumentIngestionService.ingestDocument(orgId, docId)
    ├── DocumentStorageProvider.read(storageKey)
    ├── PagePdfDocumentReader.get()                 [Spring AI PDFBox reader]
    ├── chunkPages(pages, 1000, 150)
    ├── DocumentChunkRepository.deleteByDocumentId(docId)
    ├── EmbeddingModel.embed(chunk)                 [Spring AI]
    ├── DocumentChunkRepository.insertChunk(...)    [pgvector vector(1536)]
    └── Document.setIngestionStatus(INGESTED)
```

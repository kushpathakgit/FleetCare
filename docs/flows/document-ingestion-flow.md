# Document Ingestion Flow

1. Client calls `POST /api/v1/documents` (multipart) or `POST /api/v1/documents/presign-upload` + `POST /api/v1/documents/{id}/confirm-upload` (S3 mode).
2. `DocumentService` validates MIME type (`PDF`, `PNG`, `JPEG`, `TXT`), builds tenant-prefixed key `{orgId}/{uuid}_{sanitizedFilename}`, and streams bytes to `DocumentStorageProvider` (`LocalDocumentStorageProvider` or `S3DocumentStorageProvider`).
3. Saves metadata in `documents` with `ingestion_status = PENDING` for `MANUAL` PDFs (`NOT_APPLICABLE` otherwise).
4. Enqueues `DOCUMENT_UPLOADED` into `outbox_events` (`fleetcare.documents`).
5. `OutboxPublisher` relays to Kafka → `FleetCareEventConsumers.onDocumentEvent()` → `IdempotentEventExecutor` → `DocumentIngestionService.ingestDocument()`.
6. Ingestion sets `PROCESSING`, reads PDF bytes from storage, extracts text via `PagePdfDocumentReader`, chunks with 1000-char window / 150-char overlap, deletes prior chunks for that document, embeds via Spring AI `EmbeddingModel`, inserts into `document_chunks` (`vector(1536)`), and marks `INGESTED` (or `FAILED` with `ingestion_error` on corrupt PDF / missing API key).

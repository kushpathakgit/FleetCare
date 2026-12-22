# Kafka Event Flow

```mermaid
flowchart LR
    Biz["Service Transaction<br/>(WorkOrder / Maintenance /<br/>Inspection / Document)"]
    Outbox["outbox_events<br/>(PENDING)"]
    Relay["OutboxPublisher<br/>(FOR UPDATE SKIP LOCKED)"]
    T1["fleetcare.work-orders"]
    T2["fleetcare.maintenance"]
    T3["fleetcare.documents"]
    C1["onWorkOrderEvent()<br/>(group: fleetcare-notifications)"]
    C2["onMaintenanceEvent()<br/>(group: fleetcare-maintenance)"]
    C3["onDocumentEvent()<br/>(group: fleetcare-ingestion)"]
    Idemp["IdempotentEventExecutor<br/>(processed_events UNIQUE)"]
    Side["Notifications + Cache Evict<br/>+ PDF RAG Ingestion"]
    DLT["*.DLT Topics<br/>(after 3 retries × 2s)"]

    Biz --> Outbox --> Relay
    Relay --> T1 --> C1 --> Idemp --> Side
    Relay --> T2 --> C2 --> Idemp
    Relay --> T3 --> C3 --> Idemp
    C1 -.->|Failure| DLT
    C2 -.->|Failure| DLT
    C3 -.->|Failure| DLT
```

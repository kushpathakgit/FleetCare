# 🚛 FleetCare — Fleet Maintenance & Operations Management Platform

<p align="center">
  <strong>A Multi-Tenant Fleet Management SaaS Platform Built for Reliable, Scalable and Intelligent Fleet Operations.</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-orange?logo=openjdk" />
  <img src="https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen?logo=springboot" />
  <img src="https://img.shields.io/badge/React-19-61DAFB?logo=react" />
  <img src="https://img.shields.io/badge/TypeScript-5.8-blue?logo=typescript" />
  <img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql" />
  <img src="https://img.shields.io/badge/Redis-7.4-red?logo=redis" />
  <img src="https://img.shields.io/badge/Kafka-3.9-black?logo=apachekafka" />
  <img src="https://img.shields.io/badge/Spring%20AI-1.1.8-brightgreen" />
  <img src="https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Architecture-Modular%20Monolith-purple" />
  <img src="https://img.shields.io/badge/Multi--Tenant-Enabled-success" />
  <img src="https://img.shields.io/badge/AI-RAG%20Enabled-blueviolet" />
  <img src="https://img.shields.io/badge/Test%20Coverage-78.4%25-success" />
</p>

---

## 📌 Overview

**FleetCare** is a production-oriented, multi-tenant fleet maintenance and operations management platform designed to help organizations manage their vehicles, maintenance schedules, technicians, inspections, work orders and operational documents from a centralized application.

Traditional fleet management often relies on manual maintenance tracking, disconnected operational records and reactive repair processes. FleetCare addresses these challenges through automated preventive maintenance, structured work-order management, event-driven processing and AI-assisted maintenance intelligence.

The platform follows a **Modular Monolith architecture** built with Java 21 and Spring Boot, with Apache Kafka for asynchronous event processing, Redis for caching and rate limiting, PostgreSQL for transactional persistence, and pgvector for semantic document retrieval.

It also integrates Spring AI to provide intelligent inspection summarization and a Retrieval-Augmented Generation (RAG) assistant that answers maintenance-related questions using organization-specific manuals.

### 🎯 Key Highlights

- Multi-tenant architecture with organization-level data isolation.
- Secure authentication using JWT and rotating refresh tokens.
- Automated preventive maintenance using time and mileage intervals.
- Concurrent-safe vehicle odometer updates.
- Work-order lifecycle management with enforced state transitions.
- Transactional Outbox Pattern for reliable event publishing.
- Kafka consumers with idempotent processing and dead-letter handling.
- Redis-powered dashboard caching and AI rate limiting.
- AI-powered inspection report summarization.
- RAG-based maintenance manual assistant using pgvector.
- Dockerized infrastructure with Prometheus and Grafana monitoring.

---

## 🏗️ System Architecture

FleetCare uses a **Modular Monolith with Event-Driven Processing**.

Business operations execute within a single Spring Boot application, while Kafka handles asynchronous workflows such as notifications, dashboard cache invalidation and document ingestion.

```mermaid
flowchart TB
    U["Users / Fleet Administrators / Technicians"]

    FE["React 19 + TypeScript<br/>Vite + Tailwind CSS"]

    API["Spring Boot 3.5 Backend<br/>Java 21"]

    subgraph Modules["Backend Feature Modules"]
        AUTH["Identity & Organization"]
        FLEET["Fleet Management"]
        MAINT["Preventive Maintenance"]
        WO["Work Orders"]
        TECH["Technician Management"]
        INSP["Inspections"]
        DOC["Document Management"]
        AI["Spring AI & RAG"]
        ANALYTICS["Analytics"]
        MSG["Messaging & Outbox"]
    end

    PG[("PostgreSQL 16<br/>+ pgvector")]
    REDIS[("Redis 7.4")]
    KAFKA[["Apache Kafka 3.9"]]
    S3["Local Storage / AWS S3"]
    LLM["Gemini / Ollama"]
    PROM["Prometheus"]
    GRAF["Grafana"]

    U --> FE
    FE --> API
    API --> Modules

    AUTH --> PG
    FLEET --> PG
    MAINT --> PG
    WO --> PG
    TECH --> PG
    INSP --> PG
    DOC --> PG

    ANALYTICS --> REDIS
    ANALYTICS --> PG

    MSG --> PG
    MSG --> KAFKA
    KAFKA --> MSG

    DOC --> S3
    AI --> PG
    AI --> LLM

    PROM --> API
    GRAF --> PROM
```

### Why Modular Monolith?

Instead of introducing the operational complexity of distributed microservices, FleetCare uses a modular monolith because:

- Business modules have clear package boundaries.
- Related business operations can share ACID transactions.
- Deployment and debugging remain straightforward.
- Event-driven processing is still supported through Kafka.
- Individual modules can potentially be extracted into services as future scaling requirements evolve.

---

## ⚙️ Core Features

### 1. 🔐 Authentication & Multi-Tenancy

Secure organization-based authentication and authorization.

- JWT-based access tokens.
- Short-lived access tokens and rotating refresh tokens.
- BCrypt password hashing.
- SHA-256 hashed refresh-token storage.
- Role-based access control.

**Supported roles:**

| Role | Responsibility |
|---|---|
| SUPER_ADMIN | Platform-level administration |
| FLEET_ADMIN | Organization administration |
| FLEET_MANAGER | Fleet and maintenance operations |
| TECHNICIAN | Assigned maintenance activities |

**Tenant isolation is enforced at multiple levels:**

- Authenticated organization context through `TenantContext`.
- Organization-scoped repository queries.
- Live database membership validation.
- Composite tenant-aware foreign keys.
- Organization-scoped unique constraints.

This prevents users from accessing another organization's fleet records through manipulated request parameters or identifiers.

### 2. 🚚 Fleet Management

Centralized vehicle registration and fleet tracking.

- Vehicle registration and management.
- VIN and registration-number uniqueness per organization.
- Vehicle search, filtering, sorting and pagination.
- Vehicle status tracking.
- Odometer history and mileage tracking.
- Vehicle maintenance history.

**Concurrency protection:**

Odometer updates use PostgreSQL `PESSIMISTIC_WRITE` locking to prevent concurrent updates from reducing the recorded mileage.

### 3. 🔧 Preventive Maintenance Engine

An automated maintenance engine evaluates vehicle maintenance requirements.

Maintenance plans can be configured using:

- Mileage-based intervals.
- Time-based intervals.
- Vehicle-specific plans.
- Vehicle-category-based plans.

**Whichever comes first:** FleetCare evaluates both time and mileage conditions and selects the more severe maintenance status.

```mermaid
flowchart TD
    A["Maintenance Scheduler / Manual Trigger"]
    B["Load Active Maintenance Plans"]
    C["Identify Applicable Vehicles"]
    D["Evaluate Date and Mileage"]
    E{"Maintenance Due?"}
    F["Update Maintenance State"]
    G["Generate Preventive Work Order"]
    H["Publish MAINTENANCE_DUE Event"]
    I["Skip Duplicate Work Order"]

    A --> B --> C --> D --> E
    E -->|No| F
    E -->|Yes| G --> H
    G -.->|Existing occurrence| I
```

**Duplicate prevention:**

- Service-level occurrence checks.
- PostgreSQL partial unique index.
- Stable maintenance occurrence keys.

### 4. 📋 Work Order Management

Manage the complete vehicle maintenance lifecycle.

- Create and update work orders.
- Assign technicians.
- Track maintenance progress.
- Record repair notes.
- Track replacement parts and costs.
- Maintain immutable maintenance records.
- Automatically update vehicle maintenance status.

**Work-order state machine:**

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> TRIAGED
    CREATED --> CANCELLED
    TRIAGED --> ASSIGNED
    TRIAGED --> CANCELLED
    ASSIGNED --> IN_PROGRESS
    ASSIGNED --> CANCELLED
    IN_PROGRESS --> WAITING_FOR_PARTS
    WAITING_FOR_PARTS --> IN_PROGRESS
    IN_PROGRESS --> COMPLETED
    COMPLETED --> [*]
    CANCELLED --> [*]
```

Invalid state transitions are rejected with HTTP `409 Conflict`.

**Concurrency handling:**

- Optimistic locking using JPA `@Version`.
- Pessimistic vehicle locking during critical updates.
- Transactional completion of work orders and maintenance records.

### 5. 👨‍🔧 Technician Management

- Technician registration and management.
- Technician specializations.
- Organization-scoped technician assignments.
- Active workload tracking.
- Assignment history.
- Technician-to-work-order association.

### 6. 📝 Inspection Management

Record and manage vehicle inspections.

- Inspection report creation.
- Defect identification and severity tracking.
- Draft and submission workflows.
- Automatic follow-up work-order generation.
- Inspection history.
- AI-assisted inspection summarization.

### 7. 📁 Document Management

Centralized document storage and retrieval.

- PDF, PNG, JPEG and TXT uploads.
- Organization-specific document ownership.
- Document metadata stored in PostgreSQL.
- Binary storage through local filesystem or AWS S3.
- Presigned URLs for S3 uploads and downloads.
- Maintenance manual ingestion for RAG.

### 8. 📊 Operational Analytics

The dashboard provides fleet-level operational insights.

- Total and active vehicles.
- Vehicles requiring maintenance.
- Overdue maintenance plans.
- Open and completed work orders.
- Monthly maintenance activity.
- Technician workload distribution.

**Redis caching:**

- Organization-specific cache keys.
- Configurable TTL (default: 60 seconds).
- Event-driven cache invalidation.
- Post-transaction cache eviction.
- PostgreSQL fallback when Redis is unavailable.

---

## 🤖 AI-Powered Features

FleetCare integrates **Spring AI** to introduce intelligent assistance into fleet maintenance operations.

Two focused AI capabilities are implemented.

### 1. AI Inspection Summarization

The inspection summarizer analyzes technician observations and generates structured maintenance insights.

**Input:**

Technician observations, inspection details and reported defects.

**Output:**

- Inspection summary.
- Extracted observations.
- Suggested maintenance category.
- Suggested priority.
- Human review requirement.

The AI-generated output always enforces:

`reviewRequired = true`

AI recommendations are advisory. Technicians must review the output before taking safety-critical actions.

### 2. RAG-Based Maintenance Manual Assistant

FleetCare implements Retrieval-Augmented Generation using Spring AI and PostgreSQL pgvector.

Users can upload maintenance manuals and ask questions about their contents.

**Document ingestion pipeline:**

```mermaid
flowchart TD
    A["Upload Maintenance PDF"]
    B["Store PDF in Local Storage / S3"]
    C["Save Document Metadata"]
    D["Transactional Outbox"]
    E["Kafka Document Event"]
    F["PDF Text Extraction"]
    G["Chunking with Overlap"]
    H["Embedding Generation"]
    I["Store Embeddings in pgvector"]

    A --> B --> C --> D --> E --> F --> G --> H --> I
```

**Retrieval and question-answering pipeline:**

```mermaid
flowchart TD
    A["User Maintenance Question"]
    B["AI Rate Limiter"]
    C["Generate Question Embedding"]
    D["Organization-Scoped Vector Search"]
    E{"Relevant Context Found?"}
    F["Return Insufficient Evidence"]
    G["Construct Grounded Prompt"]
    H["Spring AI ChatClient"]
    I["Answer with Source References"]

    A --> B --> C --> D --> E
    E -->|No| F
    E -->|Yes| G --> H --> I
```

**RAG implementation details:**

| Parameter | Configuration |
|---|---|
| PDF extraction | Spring AI PagePdfDocumentReader |
| Chunk size | 1,000 characters |
| Chunk overlap | 150 characters |
| Embedding model | Gemini `gemini-embedding-001` |
| Embedding dimensions | 1536 |
| Vector database | PostgreSQL pgvector |
| Retrieval strategy | Cosine similarity |
| Top K | 5 |
| Similarity threshold | 0.35 |

**Security and reliability:**

- Every vector query is restricted by authenticated organization ID.
- Retrieved context comes only from the organization's active documents.
- Source information includes document title, filename and page number.
- The assistant refuses to answer when retrieved evidence is insufficient.
- AI endpoints have Redis-backed rate limiting.

### Supported AI Providers

| Provider | Chat Model |
|---|---|
| Google Gemini | `gemini-3.5-flash-lite` |
| Local Ollama | `gemma4:latest` |

Embedding generation is separately configured through Google GenAI.

AI is optional. Core FleetCare operations can run with `AI_ENABLED=false`.

Configuration details: [`docs/AI_CONFIGURATION.md`](docs/AI_CONFIGURATION.md).

---

## 🔄 Event-Driven Architecture

FleetCare uses Apache Kafka and the Transactional Outbox Pattern to reliably process asynchronous business events.

### Transactional Outbox Pattern

A business transaction and its corresponding outbox event are committed together in PostgreSQL.

A background publisher subsequently sends pending events to Kafka.

```mermaid
sequenceDiagram
    participant S as Business Service
    participant DB as PostgreSQL
    participant O as Outbox Publisher
    participant K as Kafka
    participant C as Event Consumer

    S->>DB: Begin Transaction
    S->>DB: Update Business Records
    S->>DB: Insert Outbox Event
    DB-->>S: Commit Transaction

    loop Every 2 Seconds
        O->>DB: Poll using SKIP LOCKED
        O->>K: Publish Event
        K-->>O: Broker Acknowledgement
        O->>DB: Mark Event Published
    end

    K->>C: Deliver Event
    C->>DB: Check Event Idempotency
    C->>DB: Execute Database Side Effects
```

**Key implementation details:**

- `outbox_events` table.
- `FOR UPDATE SKIP LOCKED` batch polling.
- Background event publishing.
- Exponential retry backoff.
- Maximum retry configuration.
- Dead-letter topic handling.
- Consumer-side idempotency through `processed_events`.

### Kafka Topics

| Topic | Purpose |
|---|---|
| `fleetcare.work-orders` | Work-order events |
| `fleetcare.maintenance` | Maintenance and inspection events |
| `fleetcare.documents` | Document ingestion events |

Each topic has a corresponding `.DLT` dead-letter topic.

**Delivery semantics:** At-least-once message delivery with idempotent database side effects.

---

## 🧰 Technology Stack

| Category | Technology |
|---|---|
| Language | Java 21 |
| Backend Framework | Spring Boot 3.5.16 |
| Security | Spring Security, JWT |
| Persistence | Spring Data JPA, Hibernate |
| Database | PostgreSQL 16 |
| Vector Search | pgvector |
| Database Migrations | Flyway |
| Caching | Redis 7.4 |
| Messaging | Apache Kafka 3.9 |
| AI Integration | Spring AI 1.1.8 |
| AI Providers | Google Gemini, Ollama |
| Frontend | React 19, TypeScript |
| Build Tool | Vite |
| Styling | Tailwind CSS |
| Visualization | Recharts |
| Icons | Lucide React |
| File Storage | Local Filesystem, AWS S3 |
| Monitoring | Prometheus, Grafana |
| Metrics | Micrometer, Spring Boot Actuator |
| Testing | JUnit 5, Mockito, Testcontainers |
| Coverage | JaCoCo |
| Performance Testing | k6 scripts |
| Containerization | Docker, Docker Compose |
| CI/CD | GitHub Actions |
| Reverse Proxy | Nginx, Caddy |

---

## 🚀 Getting Started

### Prerequisites

Install the following:

- Java 21
- Maven 3.9+
- Node.js 20+
- npm
- Docker Desktop
- Docker Compose

### 1. Clone the Repository

```bash
git clone https://github.com/kushpathakgit/FleetCare.git

cd FleetCare
```

### 2. Configure Environment Variables

Create your local environment file:

```bash
cp .env.example .env
```

Update the configuration as required.

**Important:** Never commit `.env` or real API keys to GitHub.

### 3. Start the Application

Build and launch the complete infrastructure:

```bash
docker compose up --build -d
```

Check service status:

```bash
docker compose ps
```

View backend logs:

```bash
docker compose logs -f backend
```

### 4. Access FleetCare

| Service | Local URL |
|---|---|
| Frontend | http://localhost:5173 |
| Backend API | http://localhost:8080/api/v1 |
| Swagger UI | http://localhost:8080/swagger-ui.html |
| API Documentation | http://localhost:8080/api-docs |
| Health Check | http://localhost:8080/actuator/health |
| Prometheus | http://localhost:9090 |
| Grafana | http://localhost:3001 |

Ports can be customized using environment variables.

### 5. Enable AI Features (Optional)

To enable Gemini-powered features, update `.env`:

```env
AI_ENABLED=true
AI_PROVIDER=google-genai
GEMINI_API_KEY=your-gemini-api-key
AI_CHAT_MODEL=gemini-3.5-flash-lite

AI_EMBEDDING_PROVIDER=google-genai
AI_EMBEDDING_MODEL=gemini-embedding-001
AI_EMBEDDING_DIMENSIONS=1536
```

Restart the backend:

```bash
docker compose up -d --build backend
```

Check AI configuration:

```bash
curl http://localhost:8080/api/v1/ai/status
```

**Alternative:** Use local Ollama for chat inference by configuring `AI_PROVIDER=ollama` and `OLLAMA_BASE_URL`.

Refer to [`docs/AI_CONFIGURATION.md`](docs/AI_CONFIGURATION.md) for complete configuration and troubleshooting instructions.

---

## 🧪 Testing & Quality Assurance

FleetCare includes unit, integration, API, security, concurrency and resilience tests.

### Testing Stack

- JUnit 5
- Mockito
- Spring Boot Test
- MockMvc
- Testcontainers
- JaCoCo

### Test Coverage

According to the documented test execution results:

| Metric | Result |
|---|---:|
| Total Tests | 46 |
| Passed | 46 |
| Failed | 0 |
| Errors | 0 |
| Skipped | 0 |
| Overall Line Coverage | 78.4% |

**Coverage command:**

```bash
cd backend

mvn test jacoco:report
```

Coverage report:

```text
backend/target/site/jacoco/index.html
```

### Critical Scenarios Tested

| Scenario | Expected Behaviour |
|---|---|
| Cross-tenant data access | Access denied |
| Invalid work-order transition | HTTP 409 |
| Duplicate preventive work orders | Prevented |
| Concurrent odometer updates | No mileage regression |
| Duplicate Kafka events | No duplicate database effects |
| Kafka outage | Outbox retry and recovery |
| Redis outage | Core workflows continue |
| AI provider timeout | Graceful HTTP 503 |
| Invalid PDF ingestion | Document marked FAILED |
| Expired JWT | HTTP 401 |
| Unauthorized role access | HTTP 403 |
| Stale work-order version | HTTP 409 |

### Performance Testing

k6 scripts are provided under `performance/`:

- `vehicles-list.js`
- `dashboard.js`
- `work-orders.js`

The scripts define 50 virtual users over five minutes as the load-testing target.

**Note:** These load-test targets are not reported as measured benchmark results. The k6 scripts have not yet been executed in the documented environment.

See [`docs/testing/`](docs/testing/) for the testing strategy and quality evaluation.

---

## 📊 Monitoring & Observability

FleetCare integrates Prometheus, Grafana, Spring Boot Actuator and Micrometer.

**Monitoring capabilities include:**

- HTTP request metrics.
- Application health and readiness.
- Request latency distributions.
- Redis cache hit/miss/error counters.
- Kafka event processing.
- Transactional Outbox backlog.
- Published and failed event counters.
- Structured JSON logging in production profile.

Prometheus scrapes application metrics through:

```text
/actuator/prometheus
```

Grafana is provisioned with a FleetCare operations dashboard.

---

## 📂 Repository Structure

```text
FleetCare/
│
├── backend/
│   ├── src/main/java/com/fleetcare/
│   │   ├── ai/              # Spring AI, RAG and ingestion
│   │   ├── analytics/       # Dashboard and Redis caching
│   │   ├── common/          # Security, exceptions and audit
│   │   ├── document/        # Document storage and management
│   │   ├── fleet/           # Vehicle and odometer management
│   │   ├── identity/        # Authentication and JWT
│   │   ├── inspection/      # Inspection reports and defects
│   │   ├── maintenance/     # Preventive maintenance engine
│   │   ├── messaging/       # Kafka, Outbox and idempotency
│   │   ├── notification/    # Notifications
│   │   ├── organization/    # Multi-tenancy and memberships
│   │   ├── technician/      # Technician management
│   │   └── workorder/       # Work-order lifecycle
│   │
│   ├── src/main/resources/
│   │   └── db/migration/    # Flyway migrations
│   │
│   └── src/test/            # Unit and integration tests
│
├── frontend/
│   └── src/
│       ├── api/
│       ├── components/
│       ├── context/
│       ├── pages/
│       └── types/
│
├── docs/
│   ├── architecture/
│   ├── deployment/
│   ├── flows/
│   ├── interview/
│   └── testing/
│
├── infra/
│   ├── caddy/
│   ├── grafana/
│   ├── prometheus/
│   └── scripts/
│
├── performance/
│
├── .github/workflows/
│
├── docker-compose.yml
├── docker-compose.prod.yml
└── .env.example
```

---

## 📚 Documentation

FleetCare includes detailed technical documentation covering architecture, implementation decisions, operational workflows, testing and interview preparation.

| Documentation | Description |
|---|---|
| [Start Here](docs/START-HERE.md) | Recommended project learning roadmap |
| [System Architecture](docs/architecture/system-architecture.md) | High-level system design |
| [Module Architecture](docs/architecture/module-architecture.md) | Backend module boundaries |
| [Database Design](docs/architecture/database-design.md) | Schema and database constraints |
| [Transactional Outbox](docs/architecture/transactional-outbox.md) | Reliable event publishing |
| [Kafka Architecture](docs/architecture/kafka-architecture.md) | Topics, consumers and DLT |
| [Redis Design](docs/architecture/redis-design.md) | Cache and rate limiting |
| [Maintenance Engine](docs/architecture/maintenance-engine.md) | Preventive maintenance logic |
| [Spring AI Architecture](docs/architecture/spring-ai-architecture.md) | AI integration |
| [RAG Pipeline](docs/architecture/rag-pipeline.md) | Document ingestion and retrieval |
| [AI Configuration](docs/AI_CONFIGURATION.md) | Gemini and Ollama configuration |
| [Testing Strategy](docs/testing/testing-strategy.md) | Test architecture |
| [Software Quality Evaluation](docs/testing/software-quality-evaluation.md) | ISO/IEC 25010-inspired evaluation |
| [Docker Setup](docs/deployment/docker-setup.md) | Container deployment |
| [AWS Deployment](docs/deployment/aws-deployment.md) | EC2, ECR, S3 and Caddy preparation |
| [Implementation Walkthrough](docs/interview/implementation-walkthrough.md) | End-to-end code execution |
| [Interview Questions](docs/interview/) | Project-specific technical preparation |

---

## ⚖️ Engineering Trade-offs & Limitations

FleetCare makes deliberate engineering trade-offs rather than introducing unnecessary distributed-system complexity.

| Area | Current Implementation | Potential Improvement |
|---|---|---|
| Architecture | Modular monolith | Extract modules when justified by scale |
| Kafka | Single-node KRaft locally | Multi-broker production cluster |
| Outbox | `SKIP LOCKED` polling | Debezium CDC or two-phase claiming |
| Rate Limiting | Redis fixed-window counter | Sliding window or token bucket |
| PDF Ingestion | Sequential embedding calls | Batched embedding generation |
| Vector Search | Fixed 1536-dimensional embeddings | Migration and re-ingestion for alternative embedding spaces |
| Deployment | Docker and AWS deployment preparation | Live cloud deployment |

**Current validation boundaries:**

- k6 performance benchmarks have not yet been executed.
- Live LLM provider integration has not been validated with production API credentials in the documented test run.
- AWS S3 and EC2 deployment configurations are prepared but have not been validated through a live AWS deployment.

---

## 🔮 Future Improvements

- Multi-broker Kafka deployment with replication.
- Advanced predictive maintenance analytics.
- Automated performance regression testing.
- Improved PDF embedding throughput.
- More extensive end-to-end RAG evaluation.
- Enhanced operational alerting.
- Production AWS deployment and infrastructure validation.

---

## 👨‍💻 Author

**Kush Pathak**

B.Tech — Computer Science and Engineering

- GitHub: [@kushpathakgit](https://github.com/kushpathakgit)
- Portfolio: [Visit Portfolio](https://portfolio-umber-pi-51.vercel.app)

---

<p align="center">
  <strong>FleetCare — Making Fleet Operations Smarter, More Reliable and More Maintainable.</strong>
</p>

<p align="center">
  Built with Java, Spring Boot, React, PostgreSQL, Redis, Kafka and Spring AI.
</p>

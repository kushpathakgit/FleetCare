# Local Development Setup

## Prerequisites
- Java 21 (Eclipse Temurin recommended)
- Maven 3.9+
- Node.js 20+ and npm
- Docker Desktop (for PostgreSQL+pgvector, Redis, Kafka, Prometheus, Grafana)

## Option A — Full Stack with Docker Compose (Recommended)
```bash
cp .env.example .env
docker compose up --build
```
Endpoints:
- Frontend: `http://localhost:5173`
- Backend: `http://localhost:8080/api/v1`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3001`

## Option B — Infra in Docker, Backend/Frontend on Host
```bash
docker compose up -d postgres redis kafka
# Backend (Terminal 1)
cd backend && mvn spring-boot:run -Dspring-boot.run.profiles=dev
# Frontend (Terminal 2)
cd frontend && npm install && npm run dev
```

## Enabling Spring AI (Optional)
Core workflows work with `AI_ENABLED=false`. To enable inspection summarization and RAG:
```env
AI_ENABLED=true
SPRING_AI_OPENAI_API_KEY=your-api-key
SPRING_AI_OPENAI_BASE_URL=https://api.openai.com
AI_CHAT_MODEL=gpt-4o-mini
AI_EMBEDDING_MODEL=text-embedding-3-small
```
Compatible with OpenAI, Groq, Gemini OpenAI-compatible endpoint, or local Ollama (`http://localhost:11434/v1`).

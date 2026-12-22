# Docker Setup

FleetCare's `docker-compose.yml` orchestrates 7 services with health checks and persistent volumes:
1. `postgres` (`pgvector/pgvector:pg16`) — healthcheck `pg_isready`, volume `postgres_data`.
2. `redis` (`redis:7.4-alpine`) — AOF enabled, healthcheck `redis-cli ping`, volume `redis_data`.
3. `kafka` (`apache/kafka:3.9.0`) — KRaft single-node broker/controller, dual listeners (`kafka:9092` internal, `localhost:29092` host), volume `kafka_data`.
4. `backend` — multi-stage `maven:3.9.9-eclipse-temurin-21-alpine` → `eclipse-temurin:21-jre-alpine`, runs as non-root user `fleetcare`, healthcheck `/actuator/health/readiness`.
5. `frontend` — multi-stage `node:22-alpine` → `nginx:1.27-alpine`, reverse-proxies `/api/` to `backend:8080`.
6. `prometheus` (`prom/prometheus:v3.1.0`) — scrapes `/actuator/prometheus` every 15s.
7. `grafana` (`grafana/grafana:11.4.0`) — auto-provisioned Prometheus datasource + FleetCare operations dashboard.

## Useful Commands
```bash
docker compose up --build -d
docker compose ps
docker compose logs -f backend
docker compose down          # keep volumes
docker compose down -v       # wipe database, cache, Kafka data
```

# AWS EC2 Deployment Guide

> **Note:** FleetCare has *not* been deployed to a live AWS account from this environment because AWS credentials/infrastructure were not supplied. All deployment artifacts (`docker-compose.prod.yml`, `infra/caddy/Caddyfile`, `infra/scripts/backup-db.sh`, `.github/workflows/deploy.yml`) are prepared and ready.

## 1. EC2 Instance Setup
- Launch Ubuntu 24.04 LTS on **t3.medium** or larger (2 vCPU, 4 GB RAM minimum for PostgreSQL + Kafka + Redis + Spring Boot).
- Attach an IAM Instance Profile allowing `ecr:GetAuthorizationToken`, `ecr:BatchGetImage`, and `s3:GetObject`, `s3:PutObject`, `s3:DeleteObject` on your FleetCare documents bucket (no static AWS keys needed on EC2!).

## 2. Security Group Rules
| Type | Port | Source | Purpose |
|---|---:|---|---|
| SSH | 22 | Your IP only | Administration |
| HTTP | 80 | 0.0.0.0/0 | Caddy ACME HTTP-01 & HTTPS redirect |
| HTTPS | 443 | 0.0.0.0/0 | Public app & API traffic |

Do **not** expose ports `5432`, `6379`, `9092`, `8080`, `9090`, or `3001` publicly. Access Grafana via SSH tunnel: `ssh -L 3001:localhost:3001 ubuntu@<ec2-ip>`.

## 3. Install Docker & Docker Compose
```bash
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker ubuntu
newgrp docker
```

## 4. Environment Variables & Secrets
Create `/opt/fleetcare/.env` (`chmod 600 .env`) with strong values for `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `JWT_SECRET` (`openssl rand -base64 64`), `DOMAIN`, `ACME_EMAIL`, `AWS_S3_BUCKET`, `AWS_REGION`, `ECR_REGISTRY`, `ECR_BACKEND_REPO`, `ECR_FRONTEND_REPO`, `GRAFANA_ADMIN_PASSWORD`, and optional AI keys.

## 5. ECR Image Publishing
Create two private ECR repositories: `fleetcare-backend` and `fleetcare-frontend`. Configure GitHub repository secrets (`AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `EC2_HOST`, `EC2_USER`, `EC2_SSH_KEY`) and push a tag `v1.0.0` to trigger `.github/workflows/deploy.yml`.

## 6. Deployment & HTTPS
```bash
cd /opt/fleetcare
docker compose -f docker-compose.prod.yml pull
docker compose -f docker-compose.prod.yml up -d
```
Caddy (`infra/caddy/Caddyfile`) automatically provisions and renews Let's Encrypt TLS certificates for `$DOMAIN`.

## 7. Backup & Restore
Schedule `infra/scripts/backup-db.sh` via cron (daily at 02:00 UTC):
```cron
0 2 * * * /opt/fleetcare/infra/scripts/backup-db.sh >> /var/log/fleetcare-backup.log 2>&1
```
Restore test:
```bash
gunzip -c fleetcare_TIMESTAMP.sql.gz | docker exec -i fleetcare-postgres psql -U fleetcare -d fleetcare
```

## 8. Monitoring
- Readiness probe: `https://<domain>/actuator/health/readiness`
- Grafana dashboard (via SSH tunnel on `http://localhost:3001`): HTTP p95 latency, error rate, outbox backlog, Kafka consumer throughput, Redis cache hit ratio, HikariCP pool usage.

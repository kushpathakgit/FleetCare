#!/usr/bin/env bash
set -euo pipefail

# Daily PostgreSQL backup script for FleetCare (run via cron on EC2)
BACKUP_DIR="${BACKUP_DIR:-/opt/fleetcare/backups}"
TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
BACKUP_FILE="${BACKUP_DIR}/fleetcare_${TIMESTAMP}.sql.gz"
RETENTION_DAYS="${RETENTION_DAYS:-14}"

mkdir -p "${BACKUP_DIR}"

docker exec fleetcare-postgres pg_dump -U "${POSTGRES_USER:-fleetcare}" -d "${POSTGRES_DB:-fleetcare}" \
  | gzip > "${BACKUP_FILE}"

echo "[$(date -u)] Backup saved: ${BACKUP_FILE} ($(du -h "${BACKUP_FILE}" | cut -f1))"

if [[ -n "${AWS_BACKUP_S3_URI:-}" ]]; then
  aws s3 cp "${BACKUP_FILE}" "${AWS_BACKUP_S3_URI}/$(basename "${BACKUP_FILE}")"
  echo "[$(date -u)] Uploaded to ${AWS_BACKUP_S3_URI}"
fi

find "${BACKUP_DIR}" -name "fleetcare_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete

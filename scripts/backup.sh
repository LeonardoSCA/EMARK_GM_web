#!/usr/bin/env bash
# Backup lógico de PostgreSQL para Emark GM.
# Uso:
#   PGPASSWORD=1234 ./scripts/backup.sh
#   DB_NAME=emark_gm_db DB_HOST=localhost DB_PORT=5432 DB_USER=postgres ./scripts/backup.sh
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-emark_gm_db}"
DB_USER="${DB_USER:-postgres}"
BACKUP_DIR="${BACKUP_DIR:-${PROJECT_DIR}/backups}"
RETENTION_DAYS="${RETENTION_DAYS:-7}"
PG_DUMP="${PG_DUMP:-pg_dump}"
LOG_DIR="${LOG_DIR:-${PROJECT_DIR}/logs}"
STAMP="$(date +%Y%m%d_%H%M%S)"
FILE="${BACKUP_DIR}/emark_gm_${STAMP}.dump"

mkdir -p "${BACKUP_DIR}" "${LOG_DIR}"

log() {
  local level="$1"; shift
  echo "$(date -Iseconds) [${level}] $*" | tee -a "${LOG_DIR}/backup-script.log"
}

trap 'log ERROR "Backup falló en la línea ${LINENO}"; exit 1' ERR

if ! command -v "${PG_DUMP}" >/dev/null 2>&1; then
  log ERROR "No se encontró '${PG_DUMP}'. Instala las herramientas de PostgreSQL o define PG_DUMP."
  exit 1
fi

log INFO "Iniciando backup database=${DB_NAME} host=${DB_HOST} puerto=${DB_PORT} archivo=${FILE}"

export PGPASSWORD="${PGPASSWORD:-}"
export PGCONNECT_TIMEOUT="${PGCONNECT_TIMEOUT:-30}"

"${PG_DUMP}" \
  --host="${DB_HOST}" \
  --port="${DB_PORT}" \
  --username="${DB_USER}" \
  --dbname="${DB_NAME}" \
  --format=custom \
  --no-owner \
  --no-privileges \
  --file="${FILE}"

if [[ ! -s "${FILE}" ]]; then
  log ERROR "pg_dump finalizó sin generar un archivo válido"
  exit 1
fi

if command -v sha256sum >/dev/null 2>&1; then
  HASH="$(sha256sum "${FILE}" | awk '{print $1}')"
else
  HASH="$(shasum -a 256 "${FILE}" | awk '{print $1}')"
fi
echo "${HASH}  $(basename "${FILE}")" > "${FILE}.sha256"

SIZE="$(wc -c < "${FILE}" | tr -d ' ')"
cat > "${FILE}.json" <<EOF
{
  "aplicacion": "emark-gm",
  "fecha": "$(date -Iseconds)",
  "baseDatos": "${DB_NAME}",
  "servidor": "${DB_HOST}",
  "puerto": ${DB_PORT},
  "archivo": "$(basename "${FILE}")",
  "tamanoBytes": ${SIZE},
  "sha256": "${HASH}",
  "formato": "pg_dump-custom",
  "origen": "script-backup.sh"
}
EOF

log INFO "Backup completado archivo=${FILE} tamanoBytes=${SIZE} sha256=${HASH}"

find "${BACKUP_DIR}" -maxdepth 1 -type f -name 'emark_gm_*.dump*' \
  -mtime "+${RETENTION_DAYS}" -print -delete | while read -r old; do
    log INFO "Backup antiguo eliminado archivo=$(basename "${old}") retencionDias=${RETENTION_DAYS}"
  done

exit 0

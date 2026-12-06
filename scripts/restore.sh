#!/usr/bin/env bash
# Restaura un backup de Emark GM.
# ADVERTENCIA: usa --clean y sobrescribe la base destino.
# Uso:
#   PGPASSWORD=1234 ./scripts/restore.sh backups/emark_gm_20261205_020000.dump --force
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

BACKUP_FILE="${1:-}"
FORCE="${2:-}"
DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-emark_gm_db}"
DB_USER="${DB_USER:-postgres}"
PG_RESTORE="${PG_RESTORE:-pg_restore}"
LOG_DIR="${LOG_DIR:-${PROJECT_DIR}/logs}"

mkdir -p "${LOG_DIR}"

log() {
  local level="$1"; shift
  echo "$(date -Iseconds) [${level}] $*" | tee -a "${LOG_DIR}/restore-script.log"
}

if [[ -z "${BACKUP_FILE}" || ! -f "${BACKUP_FILE}" ]]; then
  log ERROR "Debes indicar un archivo de backup existente. Uso: ./scripts/restore.sh <archivo.dump> --force"
  exit 1
fi
if [[ "${FORCE}" != "--force" ]]; then
  log ERROR "Restauración cancelada. Repite con --force para confirmar que se sobrescribirá '${DB_NAME}'."
  exit 1
fi
if ! command -v "${PG_RESTORE}" >/dev/null 2>&1; then
  log ERROR "No se encontró '${PG_RESTORE}'. Instala las herramientas de PostgreSQL o define PG_RESTORE."
  exit 1
fi

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  ESPERADO="$(awk '{print $1}' "${BACKUP_FILE}.sha256")"
  if command -v sha256sum >/dev/null 2>&1; then
    ACTUAL="$(sha256sum "${BACKUP_FILE}" | awk '{print $1}')"
  else
    ACTUAL="$(shasum -a 256 "${BACKUP_FILE}" | awk '{print $1}')"
  fi
  if [[ "${ESPERADO}" != "${ACTUAL}" ]]; then
    log ERROR "El checksum del backup no coincide. Archivo posiblemente corrupto."
    exit 1
  fi
  log INFO "Checksum verificado correctamente sha256=${ACTUAL}"
else
  log WARN "El backup no tiene archivo .sha256; se omite la verificación de integridad"
fi

log INFO "Iniciando restauración database=${DB_NAME} host=${DB_HOST} archivo=${BACKUP_FILE}"
export PGPASSWORD="${PGPASSWORD:-}"

"${PG_RESTORE}" \
  --host="${DB_HOST}" \
  --port="${DB_PORT}" \
  --username="${DB_USER}" \
  --dbname="${DB_NAME}" \
  --clean --if-exists --no-owner --no-privileges --verbose \
  "${BACKUP_FILE}"

log INFO "Restauración completada correctamente database=${DB_NAME}"

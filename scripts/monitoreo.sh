#!/usr/bin/env bash
# Verifica la salud y las métricas de Emark GM mediante Spring Boot Actuator.
# Uso:
#   ./scripts/monitoreo.sh
#   BASE_URL=http://localhost:8080 TOKEN="$TOKEN" ./scripts/monitoreo.sh
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TOKEN="${TOKEN:-}"

headers=()
if [[ -n "${TOKEN}" ]]; then
  headers=(-H "Authorization: Bearer ${TOKEN}")
fi

consultar() {
  local ruta="$1"
  local inicio
  inicio="$(date +%s%3N)"
  local codigo
  codigo="$(curl -s -o /tmp/emark-monitoreo-body -w '%{http_code}' --max-time 15 "${headers[@]}" "${BASE_URL}${ruta}" || true)"
  local fin
  fin="$(date +%s%3N)"
  local duracion=$((fin - inicio))
  local cuerpo
  cuerpo="$(cat /tmp/emark-monitoreo-body 2>/dev/null || true)"
  printf '%-32s HTTP %-4s %6sms  %s\n' "${ruta}" "${codigo}" "${duracion}" "${cuerpo:0:120}"
}

echo "Monitoreo Emark GM — ${BASE_URL}"
consultar "/actuator/health"
consultar "/actuator/info"
consultar "/actuator/prometheus"
if [[ -n "${TOKEN}" ]]; then
  consultar "/actuator/metrics/emark.pedidos.creados"
  consultar "/actuator/metrics/emark.inventario.stock_bajo"
fi

ESTADO="$(curl -s --max-time 15 "${headers[@]}" "${BASE_URL}/actuator/health" | tr -d '\n' || true)"
if [[ "${ESTADO}" != *'"status":"UP"'* ]]; then
  echo "ERROR: el sistema no reporta estado UP: ${ESTADO}" >&2
  exit 1
fi

echo "Verificación completada: sistema operativo."

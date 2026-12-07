# Plan de Monitoreo — Emark GM

> **Proyecto:** Emark GM — Tienda virtual de repuestos para maquinaria pesada  
> **Stack:** Java 21 · Spring Boot 4 · Spring Security · Spring Data JDBC · PostgreSQL  
> **Herramientas:** Spring Boot Actuator · Micrometer · Prometheus · Grafana · Logback (ECS JSON)  
> **Versión del plan:** 1.0 · **Fecha:** 05 de diciembre de 2026  
> **Responsable:** Equipo de desarrollo / Administrador del sistema

---

## 1. Objetivo y alcance

Este plan define **qué se monitorea, cómo se recolecta, dónde se consulta y cómo se actúa** ante anomalías en Emark GM. Cubre:

- Disponibilidad y salud de la aplicación y de PostgreSQL.
- Rendimiento de las peticiones HTTP y de la JVM.
- Métricas funcionales del negocio (pedidos, autenticación e inventario).
- Logs estructurados con trazabilidad por petición.
- Ejecución de backups y tareas programadas.

**Fuera de alcance:** monitoreo de infraestructura de red, firewall perimetral y estaciones de trabajo (se documentan como recomendaciones).

---

## 2. Arquitectura de observabilidad

```
                         ┌─────────────────────────────┐
  Petición HTTP ────────▶│ FiltroCorrelacion (MDC)     │
  X-Correlation-ID       │ correlationId + método+ruta │
                         └──────────────┬──────────────┘
                                        │
              ┌─────────────────────────┼──────────────────────────┐
              ▼                         ▼                          ▼
   Logs de consola           Logs estructurados ECS       Spring Boot Actuator
   (legible, desarrollo)     logs/emark-gm.log            /actuator/health
              │                         │                /actuator/metrics
              │                         │                /actuator/prometheus
              │                         │                          │
              │                         ▼                          ▼
              │                  Retención 30 días        Micrometer Registry
              │                  rotación 10 MB           (métricas JVM, HTTP
              │                  total 1 GB                y negocio `emark.*`)
              │                                                    │
              │                                                    ▼
              │                                            Prometheus (scrape 15 s)
              │                                                    │
              └────────────────────────────────────────────────────▼
                                                           Grafana (dashboards)
```

- **Logs:** consola con patrón legible y archivo JSON en formato **ECS** (Elastic Common Schema) generado por Spring Boot.
- **Métricas:** Micrometer publica métricas estándar (JVM, HTTP, proceso) y métricas propias con prefijo `emark.`.
- **Salud:** Actuator agrega indicadores estándar (`db`, `diskSpace`, `ping`, `liveness`, `readiness`) y el indicador propio `indicadorSaludSistema`.
- **Recolección:** Prometheus consulta `/actuator/prometheus` cada 15 segundos.
- **Visualización:** Grafana consume Prometheus y muestra el dashboard `docs/monitoreo/grafana-dashboard.json`.

---

## 3. Herramientas configuradas

| Herramienta | Configuración | Ubicación |
|---|---|---|
| **Spring Boot Actuator** | Endpoints `health`, `info`, `metrics`, `prometheus`, `loggers` | `pom.xml`, `application.properties` |
| **Micrometer + Prometheus Registry** | Exportación de métricas en formato Prometheus | `pom.xml`, `MetricasSistemaImpl.java` |
| **Logback estructurado ECS** | Archivo JSON, rotación y retención | `application.properties` |
| **Filtro de correlación** | Cabecera `X-Correlation-ID` y MDC | `FiltroCorrelacion.java` |
| **Prometheus** | Scrape cada 15 s a `/actuator/prometheus` | `docs/monitoreo/prometheus.yml` |
| **Grafana** | Dashboard de salud, rendimiento y negocio | `docs/monitoreo/grafana-dashboard.json` |
| **Scripts de verificación** | Consulta de health, info y métricas | `scripts/monitoreo.ps1` |

### 3.1 Endpoints de monitoreo

| Endpoint | Contenido | Acceso |
|---|---|---|
| `GET /actuator/health` | Estado agregado del sistema | Público (detalles solo admin) |
| `GET /actuator/health/liveness` | Proceso vivo (Kubernetes liveness) | Público |
| `GET /actuator/health/readiness` | Aplicación lista para recibir tráfico | Público |
| `GET /actuator/info` | Nombre, versión y entorno de la aplicación | Público |
| `GET /actuator/metrics` | Catálogo de métricas disponibles | `ROLE_ADMINISTRADOR` |
| `GET /actuator/metrics/{nombre}` | Valor puntual de una métrica | `ROLE_ADMINISTRADOR` |
| `GET /actuator/prometheus` | Todas las métricas en formato Prometheus | Público para el scraper |
| `GET /actuator/loggers` | Consulta y cambio de niveles en caliente | `ROLE_ADMINISTRADOR` |

> **Nota de producción:** `/actuator/prometheus` se deja accesible para el scraper. En un despliegue real debe restringirse por red privada, VPN o autenticación básica en el reverse proxy. Para consultar `/actuator/metrics` con detalles se requiere un JWT de administrador.

Ejemplo de consulta autenticada:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/autenticacion/iniciar-sesion \
  -H "Content-Type: application/json" \
  -d '{"correo":"admin@emarkgm.com","contrasena":"admin123"}' | jq -r '.token')

curl -s -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/actuator/metrics/emark.pedidos.creados | jq
```

---

## 4. Logs estructurados

### 4.1 Configuración

| Propiedad | Valor | Efecto |
|---|---|---|
| `logging.file.name` | `logs/emark-gm.log` | Archivo de log principal |
| `logging.structured.format.file` | `ecs` | Archivo en JSON ECS (una línea por evento) |
| `logging.pattern.correlation` | `[idCorrelacion=%X{correlationId}]` | ID de correlación visible en consola |
| `logging.logback.rollingpolicy.max-file-size` | `10MB` | Rotación por tamaño |
| `logging.logback.rollingpolicy.max-history` | `30` | Retención de 30 archivos/días |
| `logging.logback.rollingpolicy.total-size-cap` | `1GB` | Límite total de logs |
| `logging.level.com.example.emarkGM` | `INFO` | Nivel de la aplicación |
| `logging.level.com.example.emarkGM.monitoreo` | `DEBUG` | Trazas de monitoreo |
| `logging.level.org.springframework.security` | `INFO` | Eventos de seguridad |

### 4.2 Campos del log estructurado

Cada línea del archivo `logs/emark-gm.log` incluye, entre otros:

| Campo | Ejemplo | Uso |
|---|---|---|
| `@timestamp` | `2026-12-05T02:00:00.123-05:00` | Fecha del evento |
| `log.level` | `INFO`, `WARN`, `ERROR` | Nivel |
| `message` | `Pedido creado id=42 ...` | Mensaje |
| `log.logger` | `...ServicioPedidoImpl` | Clase que emite |
| `service.name` | `emarkGM` | Servicio |
| `service.environment` | `local`, `produccion` | Entorno |
| `service.version` | `0.0.1-SNAPSHOT` | Versión |
| `correlationId` | UUID de la petición | Trazabilidad |
| `metodoHttp` | `POST` | Método HTTP |
| `ruta` | `/api/pedidos` | Ruta solicitada |
| `error.stack_trace` | traza completa | Solo en `ERROR` |

El identificador de correlación se devuelve en la cabecera `X-Correlation-ID`. Si el cliente no lo envía, el servidor genera un UUID.

### 4.3 Niveles y criterios de uso

| Nivel | Cuándo se usa | Ejemplos implementados |
|---|---|---|
| `TRACE` | Diagnóstico muy detallado (deshabilitado por defecto) | — |
| `DEBUG` | Detalle de flujo y tiempos de petición | `FiltroCorrelacion` (petición exitosa), `ServicioPedidoImpl` (inicio de compra) |
| `INFO` | Eventos de negocio relevantes | Pedido creado, login exitoso, producto creado/actualizado, backup exitoso, cron ejecutado |
| `WARN` | Situaciones recuperables o anómalas | Login fallido, stock bajo, pedido cancelado, error 4xx, backup fallido |
| `ERROR` | Fallos que requieren atención | Error 5xx, excepción no controlada, fallo de `pg_dump`, fallo de cron |

### 4.4 Consultas útiles

```bash
# Últimos errores
jq -c 'select(."log.level" == "ERROR")' logs/emark-gm.log | tail -20

# Seguir una petición concreta
jq -c 'select(.correlationId == "3f1c...")' logs/emark-gm.log

# Pedidos creados en las últimas horas
jq -c 'select(.message | startswith("Pedido creado"))' logs/emark-gm.log | tail -20

# Backups fallidos
jq -c 'select(."log.level" == "ERROR" and (.message | contains("backup")))' logs/emark-gm.log
```

En PowerShell:

```powershell
Get-Content .\logs\emark-gm.log | ForEach-Object { $_ | ConvertFrom-Json } |
  Where-Object { $_.'log.level' -eq 'ERROR' } | Select-Object -Last 20
```

---

## 5. Catálogo de métricas

### 5.1 Métricas de negocio (`emark.*`)

| Métrica | Tipo | Unidad | Descripción | KPI relacionado |
|---|---|---|---|---|
| `emark.pedidos.creados` | Counter | pedidos | Pedidos creados correctamente | Volumen de ventas |
| `emark.pedidos.cancelados` | Counter | pedidos | Pedidos cancelados | Tasa de cancelación |
| `emark.pedidos.monto` | DistributionSummary | soles | Monto de pedidos registrados | Ticket promedio / ingresos |
| `emark.autenticacion.intentos{resultado="exito\|fallo"}` | Counter | intentos | Intentos de login por resultado | Tasa de éxito de login ≥ 95 % |
| `emark.inventario.stock_bajo` | Gauge | productos | Productos con stock ≤ umbral (5 por defecto) | Alertas de reposición |
| `emark.inventario.productos` | Gauge | productos | Total de productos en catálogo | Integridad del catálogo |
| `emark.pedidos.registrados` | Gauge | pedidos | Pedidos registrados desde el arranque | Volumen operativo |
| `emark.backups.ejecutados{resultado="exito\|fallo"}` | Counter | ejecuciones | Backups por resultado | Backups exitosos = 100 % |
| `emark.backups.duracion` | Timer | ms | Duración del backup | RTO / rendimiento |
| `emark.backups.ultimo_exito` | Gauge | segundos epoch | Fecha del último backup exitoso | Antigüedad de backup ≤ 24 h |
| `emark.backups.ultimo_tamano_bytes` | Gauge | bytes | Tamaño del último backup | Integridad / crecimiento |
| `emark.reportes.generados` | Counter | reportes | Reportes periódicos generados | Operación de mantenimiento |

### 5.2 Métricas estándar aprovechadas

| Métrica | Uso |
|---|---|
| `http.server.requests` | Throughput, latencia p50/p95/p99 y tasa de errores por endpoint |
| `jvm.memory.used` / `jvm.memory.max` | Presión de memoria |
| `jvm.gc.pause` | Pausas de recolección de basura |
| `process.cpu.usage` | CPU del proceso Java |
| `system.cpu.usage` | CPU del host |
| `process.uptime` | Tiempo en ejecución |
| `hikaricp.connections.*` | Pool de conexiones a PostgreSQL |
| `tomcat.threads.*` | Saturación del pool de hilos HTTP |

### 5.3 Indicador de salud propio

`GET /actuator/health` incluye el componente `indicadorSaludSistema` con:

```json
{
  "status": "UP",
  "components": {
    "indicadorSaludSistema": {
      "status": "UP",
      "details": {
        "baseDatos": "CONECTADA",
        "productos": 39,
        "pedidos": 12,
        "umbralStockBajo": 5,
        "productosStockBajo": 3,
        "espacioLibreBackupsMb": 15234,
        "backup": {
          "ultimoEstado": "EXITOSO",
          "horasDesdeUltimoBackup": 6,
          "alerta": "NINGUNA"
        }
      }
    },
    "db": { "status": "UP" },
    "diskSpace": { "status": "UP" }
  }
}
```

---

## 6. KPIs, umbrales y alertas

| ID | KPI | Fórmula / fuente | Meta | Alerta |
|---|---|---|---|---|
| MON-01 | Disponibilidad | `up{job="emark-gm"}` | ≥ 99.5 % mensual | `up == 0` durante 2 min |
| MON-02 | Latencia p95 | `http_server_requests_seconds{quantile="0.95"}` | ≤ 500 ms | p95 > 1 s durante 10 min |
| MON-03 | Tasa de errores 5xx | `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m])) / sum(rate(http_server_requests_seconds_count[5m]))` | < 1 % | > 2 % durante 5 min |
| MON-04 | Tasa de éxito de login | `emark_autenticacion_intentos_total{resultado="exito"} / total` | ≥ 95 % | < 90 % durante 15 min |
| MON-05 | Stock bajo | `emark_inventario_stock_bajo` | 0 | > 0 |
| MON-06 | Backups exitosos | ratio `resultado="exito"` | 100 % | cualquier `fallo` |
| MON-07 | Antigüedad del backup | `time() - emark_backups_ultimo_exito_segundos` | ≤ 24 h | > 48 h |
| MON-08 | Memoria JVM | `jvm_memory_used_bytes / jvm_memory_max_bytes` | < 85 % | > 85 % durante 10 min |
| MON-09 | CPU del proceso | `process_cpu_usage` | < 70 % | > 85 % durante 10 min |
| MON-10 | Pedidos cancelados | `rate(emark_pedidos_cancelados_total[1h])` | < 5 % de pedidos | > 10 % en 1 h |

Ejemplos de reglas Prometheus (`docs/monitoreo/alertas.yml` como referencia):

```yaml
groups:
  - name: emark-gm
    rules:
      - alert: EmarkGmCaido
        expr: up{job="emark-gm"} == 0
        for: 2m
        labels: { severity: critico }
        annotations:
          summary: "Emark GM no responde"
          description: "La instancia {{ $labels.instance }} lleva 2 minutos caída."

      - alert: TasaErrores5xxAlta
        expr: |
          sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
          / sum(rate(http_server_requests_seconds_count[5m])) > 0.02
        for: 5m
        labels: { severity: alto }

      - alert: BackupAtrasado
        expr: time() - emark_backups_ultimo_exito_segundos > 172800
        for: 10m
        labels: { severity: critico }
        annotations:
          summary: "El último backup tiene más de 48 horas"

      - alert: StockBajo
        expr: emark_inventario_stock_bajo > 0
        for: 5m
        labels: { severity: medio }

      - alert: MemoriaJvmAlta
        expr: |
          sum(jvm_memory_used_bytes{area="heap"}) / sum(jvm_memory_max_bytes{area="heap"}) > 0.85
        for: 10m
        labels: { severity: alto }
```

---

## 7. Prometheus + Grafana

### 7.1 Levantar la stack de monitoreo

Con la aplicación corriendo en `http://localhost:8080`:

```bash
docker compose -f docker-compose.monitoreo.yml up -d
```

| Servicio | URL | Credenciales |
|---|---|---|
| Prometheus | http://localhost:9090 | — |
| Grafana | http://localhost:3000 | `admin` / `emark2026` (cambiar en producción) |

Detener la stack:

```bash
docker compose -f docker-compose.monitoreo.yml down
```

### 7.2 Importar el dashboard

1. Abrir Grafana → **Dashboards → New → Import**.
2. Cargar `docs/monitoreo/grafana-dashboard.json`.
3. Seleccionar la fuente de datos Prometheus.

El dashboard incluye: disponibilidad, peticiones por segundo, latencia p95, tasa de errores, pedidos creados, stock bajo, antigüedad del backup y memoria JVM.

### 7.3 Consultas PromQL de referencia

```promql
# Disponibilidad
up{job="emark-gm"}

# Peticiones por segundo
sum(rate(http_server_requests_seconds_count[1m]))

# Latencia p95
histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket[5m])) by (le))

# Errores 5xx (%)
100 * sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))
    / sum(rate(http_server_requests_seconds_count[5m]))

# Pedidos por hora
increase(emark_pedidos_creados_total[1h])

# Antigüedad del último backup (horas)
(time() - emark_backups_ultimo_exito_segundos) / 3600

# Stock bajo
emark_inventario_stock_bajo

# Memoria heap usada (%)
100 * sum(jvm_memory_used_bytes{area="heap"}) / sum(jvm_memory_max_bytes{area="heap"})
```

---

## 8. Procedimientos operativos

### 8.1 Revisión diaria (5 minutos)

1. Abrir `http://localhost:8080/actuator/health` y confirmar `status: UP`.
2. Revisar en Grafana: disponibilidad, errores 5xx, latencia p95 y memoria.
3. Verificar `emark.backups.ejecutados{resultado="exito"}` y la antigüedad del último backup.
4. Revisar `emark.inventario.stock_bajo` y los `WARN` de stock bajo.
5. Revisar los logs `ERROR` del último día.

### 8.2 Revisión semanal

1. Analizar tendencias de latencia, tráfico y errores.
2. Revisar intentos de login fallidos y posibles ataques de fuerza bruta.
3. Revisar el crecimiento de `logs/` y `backups/`.
4. Validar que las tareas cron se ejecutaron (buscar `CRON` en los logs).
5. Revisar reportes horarios en `logs/metricas/`.

### 8.3 Revisión mensual

1. Revisar KPIs contra metas y documentar desviaciones.
2. Ejecutar una **prueba de restauración** de backup en una base temporal.
3. Revisar dependencias y vulnerabilidades conocidas.
4. Ajustar umbrales de alerta según comportamiento real.
5. Actualizar este plan si cambian métricas, endpoints o infraestructura.

### 8.4 Runbook de incidentes

| Paso | Acción |
|---|---|
| 1. Detectar | Alerta de Prometheus, health `DOWN`, error 5xx o reporte de usuario |
| 2. Identificar | Consultar `idCorrelationId` en los logs y el endpoint afectado |
| 3. Contener | Si el fallo es de base de datos, verificar `pg_isready` y conexiones; si es de aplicación, reiniciar el servicio |
| 4. Diagnosticar | Revisar `ERROR`, métricas de JVM/CPU, pool de conexiones y espacio en disco |
| 5. Recuperar | Aplicar fix o restaurar backup según `docs/PLAN_MANTENIMIENTO.md` |
| 6. Verificar | Confirmar health `UP`, errores a 0 y latencia normal |
| 7. Documentar | Registrar causa raíz, acciones y seguimiento en el informe de incidente |

### 8.5 Escalamiento

| Severidad | Ejemplo | Tiempo de respuesta | Responsable |
|---|---|---|---|
| Crítica | App caída, DB inaccesible, backup fallido | ≤ 30 min | Administrador + desarrollo |
| Alta | Errores 5xx > 2 %, latencia p95 > 1 s | ≤ 2 h | Desarrollo |
| Media | Stock bajo, login fallido elevado | ≤ 1 día | Administrador |
| Baja | Advertencia de retención o métrica informativa | ≤ 1 semana | Desarrollo |

---

## 9. Roles y responsabilidades

| Rol | Responsabilidad |
|---|---|
| Administrador del sistema | Revisión diaria, gestión de backups, respuesta a alertas |
| Equipo de desarrollo | Ajuste de métricas, análisis de causa raíz, correcciones |
| Dirección / docente | Revisión mensual de KPIs y aprobación del plan |

---

## 10. Evidencias

```
src/main/resources/application.properties          ← configuración de logs, Actuator y métricas
src/main/java/.../controlador/config/FiltroCorrelacion.java
src/main/java/.../controlador/api/ManejadorGlobalExcepciones.java
src/main/java/.../monitoreo/MetricasSistema.java
src/main/java/.../monitoreo/MetricasSistemaImpl.java
src/main/java/.../monitoreo/IndicadorSaludSistema.java
src/main/java/.../monitoreo/EstadoBackup.java
docs/PLAN_MONITOREO.md                             ← este documento
docs/monitoreo/prometheus.yml                      ← scrape de Prometheus
docs/monitoreo/alertas.yml                         ← reglas de alerta Prometheus
docs/monitoreo/grafana-dashboard.json              ← dashboard de Grafana
docker-compose.monitoreo.yml                       ← stack Prometheus + Grafana
scripts/monitoreo.ps1                              ← verificación manual de salud y métricas
scripts/monitoreo.sh                               ← equivalente para Linux/macOS
logs/emark-gm.log                                  ← log estructurado (generado en ejecución)
logs/metricas/*.json                               ← reportes horarios de métricas
```

> **Limitación académica:** la configuración es funcional y verificable en un entorno local. Para producción se recomienda: TLS en Actuator, autenticación del scraper, retención de métricas a largo plazo (Thanos/Mimir), alertas por correo/Slack y monitoreo externo de disponibilidad.

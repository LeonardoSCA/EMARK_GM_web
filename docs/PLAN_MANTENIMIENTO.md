# Plan de Mantenimiento — Emark GM

> **Proyecto:** Emark GM — Tienda virtual de repuestos para maquinaria pesada  
> **Stack:** Java 21 · Spring Boot 4 · Spring Data JDBC · PostgreSQL  
> **Componentes:** Cron jobs con `@Scheduled` · Backups `pg_dump` · Scripts PowerShell/Bash  
> **Versión del plan:** 1.0 · **Fecha:** 05 de diciembre de 2026  
> **Responsable:** Equipo de desarrollo / Administrador del sistema

---

## 1. Objetivo y alcance

Definir los **procedimientos de mantenimiento preventivo y correctivo** de Emark GM para garantizar:

- Disponibilidad de la aplicación y de la base de datos.
- Recuperabilidad ante pérdida de datos mediante backups verificables.
- Limpieza controlada de logs y archivos temporales.
- Ejecución automatizada y auditable de tareas programadas.
- Operación reproducible mediante scripts documentados.

**Alcance:** aplicación Spring Boot, base de datos PostgreSQL, logs, backups y scripts operativos.

---

## 2. Cron jobs implementados

Las tareas se ejecutan con `@Scheduled` (Spring Scheduling), zona horaria `America/Lima` y un pool dedicado de 4 hilos para evitar que un backup bloquee otras tareas. Todas capturan sus excepciones y registran su ejecución con un `correlationId` con prefijo `cron-`.

| Tarea | Método | Cron por defecto | Propósito | Salida |
|---|---|---|---|---|
| Backup de base de datos | `TareasProgramadas.ejecutarBackupProgramado()` | `0 0 2 * * *` (02:00 diario) | Backup lógico con `pg_dump`, checksum y metadatos | `backups/emark_gm_*.dump` |
| Limpieza de logs y backups | `TareasProgramadas.ejecutarLimpiezaProgramada()` | `0 30 3 * * *` (03:30 diario) | Aplica retención de logs (30 días) y backups (7 días) | Logs eliminados |
| Verificación de stock | `TareasProgramadas.verificarStockProgramado()` | `0 0 8 * * *` (08:00 diario) | Detecta productos con stock ≤ umbral y actualiza gauge | `WARN` + métrica |
| Reporte de métricas | `TareasProgramadas.generarReporteProgramado()` | `0 0 * * * *` (cada hora) | Genera informe JSON con métricas e indicadores | `logs/metricas/metricas_*.json` |
| Inicialización | `TareasProgramadas.inicializarIndicadores()` | Al arrancar | Calcula contadores iniciales de inventario | Log `INFO` |

### 2.1 Configuración

Todas las tareas se configuran en `application.properties` o por variables de entorno:

| Propiedad | Variable de entorno | Valor por defecto |
|---|---|---|
| `mantenimiento.habilitado` | `MANTENIMIENTO_HABILITADO` | `true` |
| `mantenimiento.zona-horaria` | `MANTENIMIENTO_ZONA` | `America/Lima` |
| `mantenimiento.backup.habilitado` | `BACKUP_HABILITADO` | `true` |
| `mantenimiento.backup.directorio` | `BACKUP_DIR` | `backups` |
| `mantenimiento.backup.retencion-dias` | `BACKUP_RETENCION_DIAS` | `7` |
| `mantenimiento.backup.cron` | `BACKUP_CRON` | `0 0 2 * * *` |
| `mantenimiento.backup.pg-dump` | `PG_DUMP` | `pg_dump` |
| `mantenimiento.backup.timeout-segundos` | `BACKUP_TIMEOUT_SEGUNDOS` | `300` |
| `mantenimiento.limpieza.cron` | `LIMPIEZA_CRON` | `0 30 3 * * *` |
| `mantenimiento.limpieza.logs-retencion-dias` | `LOGS_RETENCION_DIAS` | `30` |
| `mantenimiento.stock.cron` | `STOCK_CRON` | `0 0 8 * * *` |
| `mantenimiento.stock.umbral` | `STOCK_UMBRAL` | `5` |
| `mantenimiento.reporte.cron` | `REPORTE_CRON` | `0 0 * * * *` |
| `mantenimiento.reporte.directorio` | `REPORTE_DIR` | `logs/metricas` |
| `mantenimiento.reporte.retencion-dias` | `REPORTE_RETENCION_DIAS` | `7` |

Para deshabilitar todas las tareas (por ejemplo, en pruebas):

```bash
MANTENIMIENTO_HABILITADO=false
```

### 2.2 Ejecución manual desde la API

Los administradores pueden disparar las tareas sin esperar al cron:

| Método | Endpoint | Acción |
|---|---|---|
| `GET` | `/api/mantenimiento/estado` | Último backup, backups disponibles, indicadores y métricas |
| `POST` | `/api/mantenimiento/backup` | Ejecuta un backup inmediato |
| `POST` | `/api/mantenimiento/reporte` | Genera un reporte de métricas inmediato |
| `POST` | `/api/mantenimiento/limpieza` | Aplica la retención de logs y backups |

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/autenticacion/iniciar-sesion \
  -H "Content-Type: application/json" \
  -d '{"correo":"admin@emarkgm.com","contrasena":"admin123"}' | jq -r '.token')

curl -s -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/mantenimiento/backup | jq

curl -s -H "Authorization: Bearer $TOKEN" \
  http://localhost:8080/api/mantenimiento/estado | jq
```

### 2.3 Verificación de los cron jobs
Buscar en el log estructurado:

```bash
jq -c 'select(.correlationId | startswith("cron-"))' logs/emark-gm.log
```

Ejemplo de salida esperada:

```json
{"@timestamp":"2026-12-05T02:00:00.120-05:00","log.level":"INFO","message":"CRON backup: iniciando ejecución programada","correlationId":"cron-backup-1764918000000"}
{"@timestamp":"2026-12-05T02:00:03.540-05:00","log.level":"INFO","message":"Backup completado archivo=... duracionMs=3420","correlationId":"cron-backup-1764918000000"}
```

---

## 3. Política de backups

### 3.1 Características

| Aspecto | Definición |
|---|---|
| Herramienta | `pg_dump` en formato personalizado (`--format=custom`) |
| Contenido | Esquema y datos de la base `emark_gm_db` |
| Frecuencia | Diaria a las 02:00 (`America/Lima`) |
| Ubicación | `backups/` (configurable con `BACKUP_DIR`) |
| Nombre | `emark_gm_yyyyMMdd_HHmmss.dump` |
| Integridad | Checksum SHA-256 en `*.dump.sha256` |
| Metadatos | JSON en `*.dump.json` (fecha, base, tamaño, checksum, duración) |
| Retención | 7 días (configurable) |
| **RPO** | ≤ 24 horas |
| **RTO** | ≤ 2 horas |
| Cifrado en reposo | No implementado; recomendado para producción (BitLocker/LUKS o `gpg`) |
| Off-site | No implementado; recomendado copiar a almacenamiento externo |

### 3.2 Flujo del backup automático

```
02:00  Cron @Scheduled
  │
  ├─ Crear directorio backups/ si no existe
  ├─ Ejecutar pg_dump con PGPASSWORD en el entorno del proceso hijo
  ├─ Validar código de salida y tamaño > 0
  ├─ Calcular SHA-256 y escribir *.sha256
  ├─ Escribir metadatos *.json
  ├─ Actualizar métricas emark.backups.*
  ├─ Actualizar EstadoBackup (visible en /actuator/health)
  └─ Aplicar retención: eliminar archivos > 7 días
```

### 3.3 Backup manual

**Windows (PowerShell):**

```powershell
# La contraseña se toma de PGPASSWORD o se pasa con -Password
$env:PGPASSWORD = "1234"
.\scripts\backup.ps1 -Server localhost -Database emark_gm_db -RetentionDays 7
```

**Linux/macOS:**

```bash
PGPASSWORD=1234 ./scripts/backup.sh
# Personalizado:
DB_NAME=emark_gm_db DB_HOST=localhost BACKUP_DIR=/var/backups/emark ./scripts/backup.sh
```

Verificar el resultado:

```powershell
Get-ChildItem .\backups | Sort-Object LastWriteTime -Descending | Select-Object -First 5
Get-FileHash .\backups\emark_gm_YYYYMMDD_HHMMSS.dump -Algorithm SHA256
```

```bash
ls -lh backups/ | tail -5
sha256sum -c backups/emark_gm_YYYYMMDD_HHMMSS.dump.sha256
```

### 3.4 Restauración

> ⚠️ **Advertencia:** la restauración usa `--clean --if-exists` y **sobrescribe** los objetos de la base destino. Nunca ejecutar directamente sobre producción sin backup previo y ventana de mantenimiento.

**Windows:**

```powershell
$env:PGPASSWORD = "1234"
.\scripts\restore.ps1 `
  -BackupFile ".\backups\emark_gm_20261205_020000.dump" `
  -Database "emark_gm_db" `
  -Force
```

**Linux/macOS:**

```bash
PGPASSWORD=1234 ./scripts/restore.sh backups/emark_gm_20261205_020000.dump --force
```

**Procedimiento recomendado de restauración:**

1. Detener la aplicación (`Ctrl+C` o detener el servicio).
2. Crear un backup de seguridad del estado actual.
3. Verificar el checksum del backup a restaurar.
4. Restaurar en una base temporal (`emark_gm_restore_test`) para validar.
5. Ejecutar verificaciones: conteo de tablas, usuarios, productos y pedidos.
6. Restaurar en la base definitiva durante la ventana de mantenimiento.
7. Iniciar la aplicación y verificar `/actuator/health`.
8. Documentar fecha, backup usado, duración y resultado.

**Prueba de restauración mensual (obligatoria):**

```bash
createdb -U postgres emark_gm_restore_test
PGPASSWORD=1234 ./scripts/restore.sh backups/emark_gm_20261205_020000.dump --force
psql -U postgres -d emark_gm_restore_test -c "SELECT COUNT(*) FROM productos;"
dropdb -U postgres emark_gm_restore_test
```

### 3.5 Programación externa (alternativa)

Si se prefiere no depender del proceso Java, se puede programar el script con el sistema operativo.

**Windows — Programador de tareas:**

```powershell
$action = New-ScheduledTaskAction -Execute "powershell.exe" `
  -Argument "-NoProfile -ExecutionPolicy Bypass -File `"C:\USUARIO\Omar\archivador\EMARK_GM_web\scripts\backup.ps1`""
$trigger = New-ScheduledTaskTrigger -Daily -At 2:00AM
Register-ScheduledTask -TaskName "EmarkGM-BackupDiario" -Action $action -Trigger $trigger `
  -Description "Backup diario de la base de datos Emark GM" -RunLevel Highest
```

> Configurar `PGPASSWORD` en el entorno del usuario que ejecuta la tarea o usar un archivo de credenciales protegido (`%APPDATA%\postgresql\pgpass.conf`).

**Linux — crontab (`crontab -e`):**

```cron
# Backup diario a las 02:00
0 2 * * * PGPASSWORD=1234 /opt/emark/scripts/backup.sh >> /opt/emark/logs/cron-backup.log 2>&1

# Verificación de salud cada 5 minutos
*/5 * * * * /usr/bin/curl -fsS http://localhost:8080/actuator/health > /dev/null || echo "Emark GM caído" | logger -t emark
```

---

## 4. Scripts operativos

| Script | Plataforma | Función | Ejemplo |
|---|---|---|---|
| `scripts/backup.ps1` | Windows | Backup con `pg_dump`, checksum, metadatos y retención | `.\scripts\backup.ps1 -Password 1234` |
| `scripts/backup.sh` | Linux/macOS | Equivalente en Bash | `PGPASSWORD=1234 ./scripts/backup.sh` |
| `scripts/restore.ps1` | Windows | Restauración con verificación de checksum | `.\scripts\restore.ps1 -BackupFile ... -Force` |
| `scripts/restore.sh` | Linux/macOS | Equivalente en Bash | `PGPASSWORD=1234 ./scripts/restore.sh ... --force` |
| `scripts/monitoreo.ps1` | Windows | Consulta health, info, Prometheus y métricas | `.\scripts\monitoreo.ps1` |
| `scripts/monitoreo.sh` | Linux/macOS | Equivalente en Bash | `TOKEN="$TOKEN" ./scripts/monitoreo.sh` |

Los scripts:

- Registran su ejecución en `logs/backup-script.log`, `logs/restore-script.log` o la consola.
- Devuelven código de salida `0` en éxito y `1` en fallo (apto para cron/scheduler).
- No escriben contraseñas en logs ni en la línea de comandos.
- Aplican la misma política de retención que el servicio Java.

### 4.1 Requisitos

- Cliente de PostgreSQL con `pg_dump` y `pg_restore` en el `PATH` o ruta configurada.
- Permisos de escritura en `backups/` y `logs/`.
- PowerShell 5.1+ (Windows) o Bash 4+ (Linux/macOS).

---

## 5. Limpieza y retención

| Elemento | Retención | Mecanismo |
|---|---|---|
| Logs de aplicación | 30 días / 1 GB total | Logback rolling policy + cron de limpieza |
| Backups `.dump` | 7 días | Cron de limpieza + retención de scripts |
| Reportes de métricas | 7 días | `ServicioMantenimientoImpl.limpiarReportesAntiguos()` |
| Logs de scripts | Sin rotación automática | Revisar mensualmente; rotar manualmente |

Archivos generados:

```
logs/
├── emark-gm.log                 ← log estructurado activo
├── emark-gm.2026-12-04.0.gz     ← log rotado
├── metricas/
│   └── metricas_20261205_020000.json
├── backup-script.log
└── restore-script.log

backups/
├── emark_gm_20261205_020000.dump
├── emark_gm_20261205_020000.dump.sha256
└── emark_gm_20261205_020000.dump.json
```

---

## 6. Procedimientos de mantenimiento

### 6.1 Diario

1. Verificar `/actuator/health` y el estado del último backup.
2. Confirmar la ejecución del cron de backup en los logs (`CRON backup`).
3. Revisar `WARN`/`ERROR` del día.
4. Revisar stock bajo (`emark.inventario.stock_bajo`).
5. Revisar espacio libre en disco.

### 6.2 Semanal

1. Revisar el tamaño y crecimiento de `backups/` y `logs/`.
2. Confirmar que la retención eliminó archivos antiguos.
3. Revisar reportes de métricas en `logs/metricas/`.
4. Revisar intentos de login fallidos y errores 5xx.
5. Verificar que las tareas programadas siguen activas.

### 6.3 Mensual

1. Ejecutar una prueba de restauración en base temporal.
2. Revisar y actualizar dependencias (`mvn dependency:tree`, `mvn versions:display-dependency-updates`).
3. Revisar vulnerabilidades (`OWASP Dependency-Check`).
4. Revisar capacidad de disco y proyección de crecimiento.
5. Actualizar este plan y registrar evidencias.

### 6.4 Trimestral / anual

1. Prueba de recuperación completa ante desastre (DRP).
2. Revisión de credenciales y rotación de secretos (JWT, DB).
3. Revisión de la política de retención y del RPO/RTO.
4. Actualización de la versión de PostgreSQL y de Java LTS.

---

## 7. Guía de solución de problemas

| Síntoma | Causa probable | Solución |
|---|---|---|
| `CRON backup: falló` con “No se pudo ejecutar” | `pg_dump` no instalado o no está en PATH | Instalar PostgreSQL Client o configurar `PG_DUMP` con la ruta completa |
| `pg_dump terminó con código 1` | Credenciales incorrectas, base inexistente o sin permisos | Verificar `spring.datasource.*`, `pg_isready`, permisos del usuario |
| `Timeout de backup` | Base muy grande o servidor lento | Aumentar `BACKUP_TIMEOUT_SEGUNDOS` o ejecutar en ventana de mantenimiento |
| Check de salud `DOWN` | PostgreSQL inaccesible | Verificar servicio PostgreSQL, red y credenciales |
| `Backup atrasado` en health | El cron no se ejecutó o falló | Revisar logs `cron-backup`, ejecutar backup manual |
| No se generan reportes | Directorio sin permisos o tarea deshabilitada | Revisar `REPORTE_DIR`, `MANTENIMIENTO_HABILITADO` y logs |
| Logs no rotan | Configuración de logging incorrecta | Verificar `logging.logback.rollingpolicy.*` |

### 7.1 Comandos útiles

```powershell
# Estado de PostgreSQL (Windows)
Get-Service postgresql*

# Verificar conexión
pg_isready -h localhost -p 5432 -U postgres

# Ejecutar backup manualmente
.\scripts\backup.ps1 -Password 1234

# Verificar salud
.\scripts\monitoreo.ps1

# Listar backups
Get-ChildItem .\backups | Sort-Object LastWriteTime -Descending
```

```bash
# Linux
pg_isready -h localhost -p 5432 -U postgres
./scripts/backup.sh
./scripts/monitoreo.sh
ls -lt backups/ | head
```

---

## 8. Gestión de cambios y evidencias

Cada cambio en configuración de mantenimiento debe registrarse con:

- Fecha y responsable.
- Cambio realizado (cron, retención, ruta de backup, umbral).
- Motivo y riesgo.
- Evidencia de prueba (log, archivo generado, health).
- Aprobación del administrador.

**Evidencias del proyecto:**

```
src/main/java/.../mantenimiento/ConfiguracionTareas.java
src/main/java/.../mantenimiento/TareasProgramadas.java
src/main/java/.../mantenimiento/ServicioBackup.java
src/main/java/.../mantenimiento/ServicioBackupImpl.java
src/main/java/.../mantenimiento/ServicioMantenimiento.java
src/main/java/.../mantenimiento/ServicioMantenimientoImpl.java
src/main/java/.../mantenimiento/ResultadoBackup.java
src/main/java/.../controlador/api/ControladorMantenimiento.java   ← ejecución manual vía API
src/main/resources/application.properties       ← cron y configuración de retención
scripts/backup.ps1 / backup.sh
scripts/restore.ps1 / restore.sh
scripts/monitoreo.ps1 / monitoreo.sh
docs/PLAN_MANTENIMIENTO.md                       ← este documento
docs/PLAN_MONITOREO.md
backups/                                         ← archivos generados
logs/metricas/                                   ← reportes generados
```

> **Limitación académica:** los backups se almacenan localmente y sin cifrado. Para producción se recomienda: almacenamiento off-site, cifrado en reposo, rotación de credenciales, pruebas de restauración automatizadas y monitoreo externo.

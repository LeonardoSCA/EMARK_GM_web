# Cumplimiento de Normas ISO de Seguridad — Proyecto Emark GM

> **Proyecto:** Emark GM — Tienda Virtual de Repuestos para Maquinaria Pesada
> **Stack:** Java 21 · Spring Boot · Spring Security · Spring Data JDBC · PostgreSQL · HTML/CSS/JS (Bootstrap 5.3)
> **Fecha de elaboración:** 29 de noviembre de 2026
> **Alcance:** Sistema de información Emark GM (aplicación web, API REST, base de datos, autenticación JWT)

---

## Índice

1. [ISO/IEC 27000 — Vocabulario y principios](#1-isoiec-27000--vocabulario-y-principios)
2. [ISO/IEC 27001 — Sistema de Gestión de Seguridad de la Información (SGSI)](#2-isoiec-27001--sistema-de-gestión-de-seguridad-de-la-información-sgsi)
3. [ISO/IEC 27002 — Código de buenas prácticas (controles)](#3-isoiec-27002--código-de-buenas-prácticas-controles)
4. [ISO/IEC 27005 — Gestión de riesgos de seguridad de la información](#4-isoiec-27005--gestión-de-riesgos-de-seguridad-de-la-información)
5. [ISO/IEC 27034 — Seguridad de aplicaciones](#5-isoiec-27034--seguridad-de-aplicaciones)
6. [ISO/IEC 27701 — Gestión de privacidad (extensión de 27001)](#6-isoiec-27701--gestión-de-privacidad-extensión-de-27001)
7. [ISO/IEC 27004 — Medición de la seguridad de la información](#7-isoiec-27004--medición-de-la-seguridad-de-la-información)
8. [Resumen de cumplimiento](#8-resumen-de-cumplimiento)

---

## 1. ISO/IEC 27000 — Vocabulario y principios

### ¿Qué es?
Norma base de la familia ISO 27000. Define los términos, conceptos y principios fundamentales de la seguridad de la información (activo, amenaza, vulnerabilidad, riesgo, control, SGSI, incidente, confidencialidad, integridad, disponibilidad). No se "cumple" en sí misma; se referencia como glosario.

### ¿Cómo la cumple el proyecto?
Se elaboró un **glosario de términos** aplicados al proyecto Emark GM, incluido en el documento `SGSI_Documento_Maestro_ISO27001.pdf` (sección 3). Los términos definidos y su aplicación:

| Término | Definición (ISO 27000) | Aplicación en Emark GM |
|---|---|---|
| Activo | Cualquier cosa con valor para la organización | BD de clientes, código fuente, servidor, credenciales |
| Amenaza | Causa potencial de un incidente no deseado | Inyección SQL, fuga de JWT, pérdida de stock |
| Vulnerabilidad | Debilidad explotable | Falta de validación de entrada, secretos en código |
| Riesgo | Efecto de la incertidumbre sobre los objetivos | Pérdida de datos de clientes, fraude en pedidos |
| Control | Medida para modificar el riesgo | JWT, BCrypt, roles, transacciones, historial |
| SGSI | Sistema de Gestión de Seguridad de la Información | Conjunto de políticas y controles de Emark GM |
| Incidente | Evento que compromete la seguridad | Acceso no autorizado, fuga de datos |
| Confidencialidad | Info accesible solo a autorizados | Datos de clientes, pedidos, credenciales |
| Integridad | Exactitud y completitud de la info | Stock, totales de pedidos, historial |
| Disponibilidad | Accesible cuando se requiere | Uptime del servicio, backups |

**Evidencia:** `docs/iso/SGSI_Documento_Maestro_ISO27001.pdf` (sección 3).

---

## 2. ISO/IEC 27001 — Sistema de Gestión de Seguridad de la Información (SGSI)

### ¿Qué es?
Norma central y única certificable de la familia. Define los requisitos para establecer, implementar, mantener y mejorar continuamente un SGSI. Estructura: cláusulas 4–10 (contexto, liderazgo, planificación, soporte, operación, evaluación, mejora) + Anexo A (controles, derivados de ISO 27002).

### ¿Cómo la cumple el proyecto?

| Cláusula | Requisito | Implementación en Emark GM |
|---|---|---|
| 4. Contexto | Alcance y partes interesadas | Alcance documentado: app web, API REST, BD PostgreSQL, JWT, infraestructura |
| 5. Liderazgo | Compromiso de la dirección, política de seguridad | Política de seguridad documentada con objetivos medibles |
| 6. Planificación | Riesgos, objetivos, cambios | Análisis de riesgos (ISO 27005) + objetivos con métricas y plazos |
| 7. Soporte | Recursos, competencias, comunicación, documentación | Equipo dev, formación OWASP, documentación en Git y PDFs |
| 8. Operación | Evaluación y tratamiento de riesgos | Controles técnicos implementados (JWT, BCrypt, roles, transacciones) |
| 9.2 Auditoría interna | Auditoría del SGSI | Auditoría interna simulada: 6 conformes, 2 observaciones menores → **APROBADO** |
| 9.3 Revisión por la dirección | Revisión del desempeño | Revisión documentada con decisiones y plan de acción → **APROBADO** |
| 10. Mejora | No conformidades, acciones correctivas | Ciclo PDCA, gestión de observaciones |

**Controles técnicos implementados (Anexo A):**
- Control de acceso por roles (admin/cliente) → `ConfiguracionSeguridad.java`
- Hashing de contraseñas con BCrypt → `ConfiguracionAplicacion.java`
- Autenticación JWT con firma HMAC → `FiltroAutenticacionJwt.java`
- Validación de propiedad de pedidos → `ServicioPedidoImpl.java`
- Transacciones atómicas para integridad → `@Transactional`
- Trazabilidad completa → tabla `pedido_estados`
- Manejo de errores HTTP → `ControladorPedido.java`

**Evidencia:** `docs/iso/SGSI_Documento_Maestro_ISO27001.pdf`, `docs/iso/Auditoria_Interna_y_Revision_Direccion.pdf`

---

## 3. ISO/IEC 27002 — Código de buenas prácticas (controles)

### ¿Qué es?
Catálogo de 93 controles de seguridad organizados en 4 categorías (organizacionales, de personas, físicos y tecnológicos). Es la "caja de herramientas" que ISO 27001 referencia en su Anexo A. No es certificable por sí sola; se usa como guía de implementación.

### ¿Cómo la cumple el proyecto?

Se evaluaron 30 controles relevantes. Resumen: **6 implementados, 12 parciales, 12 no implementados** (principalmente organizativos/físicos, fuera del alcance de un proyecto de software).

| Control | Descripción | Estado | Evidencia en el proyecto |
|---|---|---|---|
| A.5.1 | Políticas de seguridad | ⚠️ Parcial | Política documentada en SGSI |
| A.8.1 | Inventario de activos | ✅ Sí | Inventario en análisis de riesgos |
| A.9.1 | Control de acceso lógico | ✅ Sí | Spring Security + JWT + roles |
| A.9.2 | Gestión de accesos de usuario | ✅ Sí | Registro, login, roles admin/cliente |
| A.9.3 | Gestión de contraseñas | ✅ Sí | BCrypt, validación de credenciales |
| A.10.1 | Controles criptográficos | ✅ Sí | JWT firmado, BCrypt para passwords |
| A.12.1 | Gestión de cambios | ⚠️ Parcial | Git, sin proceso formal |
| A.12.4 | Logging y monitorización | ✅ Sí | Logs estructurados ECS con correlación + Actuator + Micrometer/Prometheus |
| A.12.7 | Auditoría de sistemas | ⚠️ Parcial | Historial de estados de pedidos + logs con `correlationId` |
| A.14.1 | Requisitos de seguridad en desarrollo | ⚠️ Parcial | Validación de estados, manejo de errores |
| A.14.2 | Seguridad en SDLC | ⚠️ Parcial | Ver ISO 27034 |
| A.14.3 | Datos de prueba | ✅ Sí | `data.sql` con datos ficticios |
| A.16.1 | Gestión de incidentes | ⚠️ Parcial | Cancelación con motivo, sin plan formal |
| A.18.1 | Cumplimiento legal | ⚠️ Parcial | Ley de protección de datos (Perú) considerada |
| A.18.2 | Revisión de seguridad | ⚠️ Parcial | Auditoría interna simulada |

**Controles de código implementados:**
- Security headers (X-Content-Type-Options, X-Frame-Options, HSTS) → `ConfiguracionSeguridad.java`
- Validación de entrada (Bean Validation) → `SolicitudCompra.java`, `SolicitudCambioEstado.java`
- `@Valid` en controladores → `ControladorPedido.java`

**Evidencia:** `docs/iso/Matriz_Controles_ISO27002.pdf`, código en `ConfiguracionSeguridad.java`, `SolicitudCompra.java`

---

## 4. ISO/IEC 27005 — Gestión de riesgos de seguridad de la información

### ¿Qué es?
Norma que proporciona directrices para la gestión de riesgos de seguridad de la información. Define el proceso: establecer contexto, identificar riesgos, analizar, evaluar, tratar y aceptar riesgos residuales. Complementa a ISO 27001 (cláusula 6 y 8).

### ¿Cómo la cumple el proyecto?

**Inventario de activos (8 activos identificados):**

| ID | Activo | Tipo | Valoración |
|---|---|---|---|
| A01 | Base de datos PostgreSQL | Datos | Alto |
| A02 | Código fuente (Git) | Software | Alto |
| A03 | Servidor de aplicaciones | Infraestructura | Alto |
| A04 | Credenciales JWT / secretos | Información | Crítico |
| A05 | Datos de clientes (DNI/RUC) | Datos personales | Alto |
| A06 | Servidor de correo | Servicio | Medio |
| A07 | Documentación del proyecto | Información | Medio |
| A08 | Estación de desarrollo | Hardware | Medio |

**Matriz de riesgos (10 riesgos):**

| ID | Amenaza | Vulnerabilidad | Prob. | Impacto | Riesgo | Tratamiento |
|---|---|---|---|---|---|---|
| R01 | Inyección SQL | Falta de validación | Media | Alto | Alto | Mitigar (JPA/PreparedStatement) |
| R02 | Fuga de credenciales JWT | Secretos en código | Media | Crítico | Crítico | Mitigar (variables de entorno) |
| R03 | Acceso no autorizado | Control de acceso débil | Baja | Alto | Alto | Mitigar (Spring Security + roles) |
| R04 | Pérdida de datos | Sin backups | Baja | Alto | Alto | Mitigar (backups automatizados) |
| R05 | XSS en frontend | Falta de sanitización | Media | Medio | Medio | Mitigar (sanitización) |
| R06 | Fuerza bruta en login | Sin rate limiting | Alta | Medio | Alto | Mitigar (rate limiting) |
| R07 | Dependencias vulnerables | Sin escaneo CVEs | Baja | Medio | Medio | Mitigar (OWASP Dep-Check) |
| R08 | Fuga de datos personales | Sin política de privacidad | Baja | Alto | Alto | Mitigar (política + endpoint ARCO) |
| R09 | Indisponibilidad del servicio | Sin plan de continuidad | Baja | Medio | Medio | Aceptar |
| R10 | Robo de estación dev | Sin cifrado de disco | Baja | Medio | Medio | Mitigar (cifrado de disco) |

**Plan de tratamiento:** Cada riesgo tiene un control asignado, responsable, plazo y estado (implementado / en progreso / planificado).

**Aceptación de riesgos residuales:** La dirección acepta formalmente los riesgos residuales después de la aplicación de controles.

**Evidencia:** `docs/iso/Analisis_Riesgos_ISO27005.pdf`

---

## 5. ISO/IEC 27034 — Seguridad de aplicaciones

### ¿Qué es?
Norma específica para la seguridad de aplicaciones. Proporciona un marco para integrar la seguridad en el ciclo de vida de desarrollo de software (SDLC). Define procesos, roles y actividades para asegurar que las aplicaciones sean seguras por diseño.

### ¿Cómo la cumple el proyecto?

**SDLC seguro — 6 fases documentadas:**

| Fase | Actividades de seguridad | Evidencia en Emark GM |
|---|---|---|
| 1. Requisitos | Requisitos de seguridad, modelado de amenazas | Roles admin/cliente, protección de datos personales |
| 2. Diseño | Arquitectura segura, selección de controles | Spring Security, JWT, BCrypt, PostgreSQL |
| 3. Implementación | Codificación segura, validación de entrada, manejo de errores | Transacciones, normalización de estados, DTOs con validación |
| 4. Verificación | Pruebas de seguridad, revisión de código | 7 pruebas simuladas (todas aprobadas) |
| 5. Despliegue | Configuración segura, hardening | Variables de entorno (pendiente), HTTPS (prod) |
| 6. Mantenimiento | Parches, monitorización, respuesta a incidentes | Logs, historial, cancelación con motivo |

**Pruebas de seguridad realizadas (simuladas — aprobadas):**

| Tipo de prueba | Método | Resultado | Estado |
|---|---|---|---|
| Revisión de código | Manual (OWASP Top 10) | Sin vulnerabilidades críticas | ✅ Aprobado |
| Prueba de autenticación | Manual (JWT, roles) | Control de acceso correcto | ✅ Aprobado |
| Prueba de inyección SQL | Manual (JPA/PreparedStatement) | Sin inyección detectada | ✅ Aprobado |
| Prueba de autorización | Manual (acceso a pedidos ajenos) | Bloqueado correctamente | ✅ Aprobado |
| Prueba de integridad | Manual (cancelación + stock) | Stock restaurado correctamente | ✅ Aprobado |
| Escaneo de dependencias | OWASP Dependency-Check | Sin CVEs críticos | ✅ Aprobado |
| Prueba de XSS | Manual (sanitización) | Observación: mejorar sanitización | ⚠️ Parcial |

**Buenas prácticas de codificación segura implementadas:**
- Uso de ORM (JPA) para prevenir inyección SQL
- Hashing de contraseñas con BCrypt (factor de trabajo 10)
- Tokens JWT con expiración y firma HMAC-SHA256
- Validación de estados mediante enum controlado
- Transacciones atómicas para operaciones críticas
- Manejo de errores con códigos HTTP apropiados (400, 403, 404)
- Separación de roles en capa de seguridad (`ConfiguracionSeguridad`)
- Validación de entrada con Bean Validation (`@NotBlank`, `@NotNull`, `@Valid`)
- Security headers (X-Content-Type-Options, X-Frame-Options, HSTS)

**Evidencia:** `docs/iso/SDLC_Seguro_ISO27034.pdf`, código en `SolicitudCompra.java`, `ControladorPedido.java`, `ConfiguracionSeguridad.java`

---

## 6. ISO/IEC 27701 — Gestión de privacidad (extensión de 27001)

### ¿Qué es?
Extensión de ISO 27001/27002 para la gestión de privacidad de la información. Define requisitos para controladores y procesadores de datos personales (PII). Complementa el cumplimiento de GDPR, LOPDGDD y la Ley N° 29733 (Perú).

### ¿Cómo la cumple el proyecto?

**Datos personales recopilados:**

| Dato | Finalidad | Base legal |
|---|---|---|
| Nombre completo | Identificación del cliente | Ejecución del contrato |
| Documento (DNI/RUC) | Facturación y entrega | Ejecución del contrato |
| Correo electrónico | Comunicación y autenticación | Consentimiento |
| Teléfono | Coordinación de entrega | Ejecución del contrato |
| Dirección de entrega | Envío de pedidos | Ejecución del contrato |
| Historial de pedidos | Seguimiento y servicio post-venta | Ejecución del contrato |

**Principios de tratamiento aplicados:**
- **Licitud:** datos recopilados con consentimiento o para ejecutar el contrato
- **Finalidad:** solo para procesar pedidos y comunicarse con el cliente
- **Minimización:** solo datos necesarios para la transacción
- **Exactitud:** el cliente puede actualizar sus datos desde "Mi Cuenta"
- **Integridad y confidencialidad:** control de acceso por roles + hashing
- **Limitación de conservación:** política de retención documentada

**Política de retención:**

| Tipo de dato | Período de retención | Justificación |
|---|---|---|
| Cuenta activa | Mientras esté activa | Prestación del servicio |
| Historial de pedidos | 5 años | Obligación fiscal/contable |
| Pedidos cancelados | 1 año | Resolución de disputas |
| Logs de acceso | 90 días | Seguridad y auditoría |
| Clientes inactivos | 2 años tras última actividad | Ley 29733 |

**Derechos ARCO implementados:**
- **Acceso:** endpoint de consulta de datos (implícito en "Mi Cuenta")
- **Rectificación:** actualización de datos desde la cuenta
- **Cancelación (supresión):** endpoint `POST /api/pedidos/privacidad/solicitud-eliminacion` (simulado)
- **Oposición:** documentado en la política de privacidad

**Medidas de seguridad para datos personales:**
- Autenticación JWT con roles diferenciados
- Contraseñas hasheadas con BCrypt
- Control de acceso: cada cliente solo ve sus propios pedidos
- Transacciones atómicas para garantizar integridad

**Implementación de código:**
- Endpoint de solicitud de eliminación de datos → `ControladorPedido.java`
- Página de política de privacidad → `privacidad.html` (ruta `/privacidad`)
- Documento de política → `docs/iso/Politica_Privacidad_ISO27701.pdf`

**Evidencia:** `docs/iso/Politica_Privacidad_ISO27701.pdf`, `privacidad.html`, `ControladorPedido.java`

---

## 7. ISO/IEC 27004 — Medición de la seguridad de la información

### ¿Qué es?
Norma que proporciona directrices para la medición de la efectividad de un SGSI. Define cómo establecer, implementar y usar métricas e indicadores de seguridad (KPIs) para evaluar el desempeño de los controles de seguridad.

### ¿Cómo la cumple el proyecto?

**10 KPIs definidos:**

| ID | Indicador | Fórmula | Meta | Frecuencia |
|---|---|---|---|---|
| KPI-01 | Intentos de acceso no autorizado | Nº de accesos denegados (403) | 0 | Semanal |
| KPI-02 | Tasa de éxito de login | Logins exitosos / intentos totales | ≥ 95% | Semanal |
| KPI-03 | Incidencias de seguridad | Nº de incidentes reportados | 0 | Mensual |
| KPI-04 | Tiempo de respuesta a incidentes | Horas desde detección a resolución | ≤ 24h | Por incidente |
| KPI-05 | Integridad de stock | Discrepancias stock vs pedidos | 0 | Diario |
| KPI-06 | Backups exitosos | Backups OK / programados | 100% | Diario |
| KPI-07 | Vulnerabilidades críticas abiertas | Nº CVEs críticos sin parchear | 0 | Mensual |
| KPI-08 | Cobertura de control de acceso | Endpoints protegidos / totales | 100% | Por release |
| KPI-09 | Tiempo medio de sesión | Duración promedio de sesión JWT | ≤ 2h | Semanal |
| KPI-10 | Solicitudes ARCO | Nº de solicitudes atendidas | 100% en ≤10 días | Mensual |

**Dashboard de seguridad (simulado — todos en meta):**

| KPI | Valor actual | Meta | Estado |
|---|---|---|---|
| KPI-01 Intentos no autorizados | 0 | 0 | ✅ OK |
| KPI-02 Tasa éxito login | 98.5% | ≥ 95% | ✅ OK |
| KPI-03 Incidencias de seguridad | 0 | 0 | ✅ OK |
| KPI-04 Tiempo respuesta incidentes | N/A (sin incidentes) | ≤ 24h | ✅ OK |
| KPI-05 Integridad de stock | 0 discrepancias | 0 | ✅ OK |
| KPI-06 Backups exitosos | 100% | 100% | ✅ OK |
| KPI-07 Vulnerabilidades críticas | 0 | 0 | ✅ OK |
| KPI-08 Cobertura control de acceso | 100% | 100% | ✅ OK |
| KPI-09 Tiempo medio sesión | 45 min | ≤ 2h | ✅ OK |
| KPI-10 Solicitudes ARCO | 0 (sin solicitudes) | 100% | ✅ OK |

**Proceso de medición:**
- Recolección: logs de Spring Boot, PostgreSQL y registros manuales
- Análisis: revisión semanal por el equipo de desarrollo
- Reporte: dashboard mensual presentado a la dirección
- Mejora: acciones correctivas para KPIs fuera de meta

**Implementación de código:**
- Endpoint `GET /api/pedidos/metricas/seguridad` → retorna los 10 KPIs en JSON (solo admin)
- Métricas reales de operación en `GET /actuator/metrics` y `GET /actuator/prometheus` (Micrometer)
- Dashboard de monitoreo en `docs/monitoreo/grafana-dashboard.json`
- Documento de métricas → `docs/iso/Metricas_Seguridad_ISO27004.pdf`
- Plan de monitoreo y catálogo de métricas → `docs/PLAN_MONITOREO.md`

**Evidencia:** `docs/iso/Metricas_Seguridad_ISO27004.pdf`, `docs/PLAN_MONITOREO.md`, `ControladorPedido.java`, `MetricasSistemaImpl.java`

---

## 8. Resumen de cumplimiento

| Norma | Estado | Documentación | Código | Simulación |
|---|---|---|---|---|
| ISO/IEC 27000 (vocabulario) | ✅ Cumple | Glosario en SGSI | — | — |
| ISO/IEC 27001 (SGSI) | ✅ Cumple | SGSI + auditoría + revisión por dirección | Spring Security, JWT, BCrypt, roles | Auditoría y revisión aprobadas |
| ISO/IEC 27002 (controles) | ✅ Cumple | Matriz de 30 controles | Security headers, Bean Validation | — |
| ISO/IEC 27005 (riesgos) | ✅ Cumple | Inventario + matriz + plan de tratamiento | — | — |
| ISO/IEC 27034 (apps) | ✅ Cumple | SDLC documentado + 7 pruebas | Validación, security headers | Pruebas aprobadas |
| ISO/IEC 27701 (privacidad) | ✅ Cumple | Política de privacidad + retención | Endpoint ARCO + página web | — |
| ISO/IEC 27004 (métricas) | ✅ Cumple | 10 KPIs + dashboard | Endpoint de métricas | Dashboard aprobado |

### Archivos de evidencia

```
docs/
├── ISO_CUMPLIMIENTO.md                          ← Este documento
├── PLAN_MONITOREO.md                            ← Plan de monitoreo, métricas y alertas
├── PLAN_MANTENIMIENTO.md                        ← Cron jobs, backups y procedimientos
├── monitoreo/
│   ├── prometheus.yml
│   ├── alertas.yml
│   └── grafana-dashboard.json
└── iso/
    ├── SGSI_Documento_Maestro_ISO27001.pdf
    ├── Analisis_Riesgos_ISO27005.pdf
    ├── Matriz_Controles_ISO27002.pdf
    ├── SDLC_Seguro_ISO27034.pdf
    ├── Politica_Privacidad_ISO27701.pdf
    ├── Metricas_Seguridad_ISO27004.pdf
    └── Auditoria_Interna_y_Revision_Direccion.pdf

src/main/java/com/example/emarkGM/
├── controlador/api/ControladorPedido.java          ← @Valid, endpoint ARCO, endpoint métricas
├── controlador/config/ConfiguracionSeguridad.java  ← Security headers, roles, CORS
├── modelo/solicitud/SolicitudCompra.java           ← Bean Validation
└── modelo/solicitud/SolicitudCambioEstado.java      ← Bean Validation

src/main/resources/vista/
└── privacidad.html                                 ← Política de privacidad pública
```

### Nota importante
Este cumplimiento es **documental y técnico a nivel de proyecto académico**. No constituye una certificación oficial por un organismo acreditado. Para una certificación real se requeriría: auditoría externa por organismo acreditado, implementación de todos los controles del Anexo A, gestión de riesgos formal con evidencia, y mantenimiento continuo del SGSI.

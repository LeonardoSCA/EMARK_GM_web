# ISO Aplicadas en Emark GM — Resumen Tabular

> **Proyecto:** Emark GM — Tienda virtual de repuestos para maquinaria pesada
> **Alcance:** Aplicación web, API REST, base de datos PostgreSQL, autenticación JWT y controles de seguridad.
> **Documento:** Resumen de normas ISO cumplidas, parámetros aplicados y contexto.
> **Versión:** 1.0 · **Fecha:** 05 de diciembre de 2026
> **Documento detallado relacionado:** [`ISO_CUMPLIMIENTO.md`](ISO_CUMPLIMIENTO.md)

---

## 1. Tabla general de cumplimiento

| Nº | Norma ISO/IEC | Parámetros aplicados | Contexto de aplicación en Emark GM | Estado |
|:--:|---|---|---|:--:|
| 1 | **ISO/IEC 27000** | Vocabulario y principios: activo, amenaza, vulnerabilidad, riesgo, control, SGSI, confidencialidad, integridad, disponibilidad | Glosario base para redactar el SGSI y clasificar los activos del sistema | ✅ Cumple |
| 2 | **ISO/IEC 27001** | Cláusulas 4–10 (contexto, liderazgo, planificación, soporte, operación, evaluación, mejora) + Anexo A | SGSI documentado: alcance, política, análisis de riesgos, auditoría interna y revisión por la dirección | ✅ Cumple |
| 3 | **ISO/IEC 27002** | Controles de los temas A.5 (organizacional), A.6 (personas), A.7 (físico) y A.8 (tecnológico) | Controles técnicos y organizativos: acceso, criptografía, logs, desarrollo seguro, cambios y auditoría | ✅ Cumple (parcial en controles organizativos) |
| 4 | **ISO/IEC 27005** | Proceso de gestión de riesgos: contexto, identificación, análisis, evaluación, tratamiento, aceptación y monitoreo | Inventario de 8 activos y matriz de 10 riesgos con plan de tratamiento | ✅ Cumple |
| 5 | **ISO/IEC 27034** | Seguridad de aplicaciones en el SDLC: requisitos, diseño, implementación, verificación, despliegue y mantenimiento | Prácticas de codificación segura, validación de entrada, pruebas de seguridad y hardening | ✅ Cumple |
| 6 | **ISO/IEC 27701** | Gestión de privacidad (PIMS): licitud, finalidad, minimización, exactitud, integridad, retención y derechos ARCO | Datos personales de clientes, política de privacidad, retención y endpoint de eliminación | ✅ Cumple |
| 7 | **ISO/IEC 27004** | Medición de seguridad: definición de KPIs, fórmulas, metas, frecuencia y reporte | 10 KPIs de seguridad, métricas Micrometer y dashboard de monitoreo | ✅ Cumple |

---

## 2. ISO/IEC 27001 — Parámetros por cláusula

| Cláusula | Parámetro / requisito | Aplicación en Emark GM |
|:--:|---|---|
| 4 | Contexto de la organización | Alcance definido: app web, API REST, PostgreSQL, JWT e infraestructura local |
| 5 | Liderazgo y política | Política de seguridad con objetivos medibles y responsables |
| 6 | Planificación y riesgos | Análisis de riesgos basado en ISO 27005 y plan de tratamiento |
| 7 | Soporte | Documentación en Git/PDF, formación en OWASP y recursos del equipo |
| 8 | Operación | Controles técnicos: JWT, BCrypt, roles, transacciones y backups |
| 9.2 | Auditoría interna | Auditoría simulada: 6 conformes y 2 observaciones menores → aprobada |
| 9.3 | Revisión por la dirección | Revisión documentada con decisiones y plan de acción |
| 10 | Mejora continua | Ciclo PDCA y gestión de no conformidades |

---

## 3. ISO/IEC 27002 — Controles implementados

| Control (27002:2022) | Parámetro | Aplicación en el proyecto | Estado |
|:--:|---|---|:--:|
| A.5.15 | Control de acceso | Spring Security + JWT + roles `ADMINISTRADOR` / `COMPRADOR` | ✅ |
| A.5.16 | Gestión de identidades | Registro y login de usuarios con correo único | ✅ |
| A.5.17 | Información de autenticación | Contraseñas con BCrypt; nunca en texto plano | ✅ |
| A.5.24 | Gestión de incidentes | Cancelación de pedidos con motivo e historial | ⚠️ Parcial |
| A.8.2 | Acceso privilegiado | Rutas administrativas restringidas por rol | ✅ |
| A.8.3 | Restricción de acceso a información | Cada cliente solo ve sus propios pedidos (anti-IDOR) | ✅ |
| A.8.5 | Autenticación segura | JWT firmado HMAC-SHA256 con expiración | ✅ |
| A.8.8 | Gestión de vulnerabilidades | Revisión OWASP y escaneo de dependencias | ⚠️ Parcial |
| A.8.9 | Gestión de configuración | `application.properties` + variables de entorno | ✅ |
| A.8.15 | Registro de eventos (logging) | Logs estructurados ECS con `correlationId` | ✅ |
| A.8.16 | Monitoreo de actividades | Actuator, Micrometer, Prometheus y alertas | ✅ |
| A.8.24 | Criptografía | BCrypt para contraseñas y HMAC para JWT | ✅ |
| A.8.25 | Ciclo de vida de desarrollo seguro | SDLC seguro documentado (ISO 27034) | ✅ |
| A.8.26 | Requisitos de seguridad de aplicaciones | Validación con Bean Validation y control de estados | ✅ |
| A.8.28 | Codificación segura | Consultas parametrizadas, DTOs y manejo de errores | ✅ |
| A.8.32 | Gestión de cambios | Control de versiones con Git | ⚠️ Parcial |
| A.8.34 | Protección en pruebas de auditoría | Datos ficticios en `data.sql`; sin datos reales | ✅ |

**Balance:** controles técnicos implementados; los controles organizativos, físicos y de personas quedan fuera del alcance de un proyecto de software.

---

## 4. ISO/IEC 27005 — Gestión de riesgos

| Etapa | Parámetro | Resultado en Emark GM |
|---|---|---|
| Contexto | Activos, amenazas y alcance | 8 activos identificados y valorados |
| Identificación | Riesgos sobre confidencialidad, integridad y disponibilidad | 10 riesgos identificados (R01–R10) |
| Análisis | Probabilidad × impacto | Riesgos clasificados de bajo a crítico |
| Evaluación | Nivel de riesgo aceptable | Priorización de riesgos altos y críticos |
| Tratamiento | Mitigar, transferir, aceptar o evitar | Plan con control, responsable y plazo |
| Aceptación | Riesgo residual | Aceptación formal por la dirección |
| Monitoreo | Revisión periódica | Seguimiento en revisiones del SGSI |

**Riesgos principales tratados:** inyección SQL, fuga de JWT, acceso no autorizado, pérdida de datos, XSS, fuerza bruta, dependencias vulnerables, fuga de datos personales e indisponibilidad.

---

## 5. ISO/IEC 27034 — Seguridad en el ciclo de vida

| Fase del SDLC | Parámetro de seguridad | Aplicación en Emark GM |
|:--:|---|---|
| Requisitos | Requisitos de seguridad y modelado de amenazas | Roles, protección de datos y control de acceso |
| Diseño | Arquitectura y controles | Spring Security, JWT, BCrypt, PostgreSQL |
| Implementación | Codificación segura | DTOs validados, consultas parametrizadas, transacciones |
| Verificación | Pruebas de seguridad | Caja negra, caja blanca, SQLi, XSS, JWT e IDOR |
| Despliegue | Configuración segura | Variables de entorno, HTTPS en producción |
| Mantenimiento | Parches y monitoreo | Logs, backups, cron jobs y alertas |

---

## 6. ISO/IEC 27701 — Privacidad

| Principio / requisito | Parámetro | Aplicación en Emark GM |
|---|---|---|
| Licitud | Base legal del tratamiento | Consentimiento y ejecución del contrato |
| Finalidad | Uso limitado | Solo procesar pedidos y comunicarse con el cliente |
| Minimización | Datos estrictamente necesarios | Nombre, documento, correo, teléfono y dirección |
| Exactitud | Datos actualizables | Edición desde "Mi Cuenta" |
| Integridad y confidencialidad | Protección técnica | Roles, BCrypt, JWT y acceso restringido |
| Limitación de conservación | Retención definida | Pedidos 5 años, cancelados 1 año, logs 90 días |
| Derechos ARCO | Acceso, rectificación, cancelación y oposición | Endpoint `POST /api/pedidos/privacidad/solicitud-eliminacion` |
| Transparencia | Política pública | Vista `/privacidad` |

---

## 7. ISO/IEC 27004 — KPIs de seguridad

| ID | Indicador | Fórmula / parámetro | Meta | Frecuencia |
|:--:|---|---|:--:|:--:|
| KPI-01 | Accesos no autorizados | Nº de respuestas 403 | 0 | Semanal |
| KPI-02 | Tasa de éxito de login | Logins OK / intentos totales | ≥ 95 % | Semanal |
| KPI-03 | Incidencias de seguridad | Nº de incidentes reportados | 0 | Mensual |
| KPI-04 | Tiempo de respuesta | Horas hasta resolución | ≤ 24 h | Por incidente |
| KPI-05 | Integridad de stock | Discrepancias stock vs. pedidos | 0 | Diario |
| KPI-06 | Backups exitosos | Backups OK / programados | 100 % | Diario |
| KPI-07 | Vulnerabilidades críticas | CVEs críticos sin parchear | 0 | Mensual |
| KPI-08 | Cobertura de acceso | Endpoints protegidos / totales | 100 % | Por release |
| KPI-09 | Tiempo medio de sesión | Duración promedio del JWT | ≤ 2 h | Semanal |
| KPI-10 | Solicitudes ARCO | Atendidas en plazo | 100 % en ≤ 10 días | Mensual |

---

## 8. ISO/IEC 27000 — Vocabulario aplicado

| Término | Aplicación en Emark GM |
|---|---|
| Activo | Base de datos, código fuente, servidor, credenciales y datos de clientes |
| Amenaza | Inyección SQL, fuga de JWT, acceso no autorizado, pérdida de datos |
| Vulnerabilidad | Validación insuficiente, secretos en código, ausencia de rate limiting |
| Riesgo | Pérdida de confidencialidad, integridad o disponibilidad |
| Control | JWT, BCrypt, roles, validación, transacciones, backups y logs |
| SGSI | Conjunto de políticas, controles y evidencias del proyecto |
| Confidencialidad | Solo el usuario autorizado accede a sus datos y pedidos |
| Integridad | Stock, totales e historial consistentes |
| Disponibilidad | Servicio operativo, backups y monitoreo |

---

## 9. Matriz ISO ↔ módulo del sistema

| Norma | Módulo / artefacto principal | Evidencia |
|---|---|---|
| ISO/IEC 27000 | Documentación del SGSI | `docs/iso/SGSI_Documento_Maestro_ISO27001.pdf` |
| ISO/IEC 27001 | Seguridad, roles y auditoría | `ConfiguracionSeguridad.java`, auditoría interna |
| ISO/IEC 27002 | Controles técnicos | `FiltroAutenticacionJwt.java`, `FiltroCorrelacion.java` |
| ISO/IEC 27005 | Análisis de riesgos | `docs/iso/Analisis_Riesgos_ISO27005.pdf` |
| ISO/IEC 27034 | SDLC seguro y pruebas | `docs/INFORME_PRUEBAS.md`, `SolicitudCompra.java` |
| ISO/IEC 27701 | Privacidad y datos personales | `privacidad.html`, `ControladorPedido.java` |
| ISO/IEC 27004 | Métricas y monitoreo | `MetricasSistemaImpl.java`, `docs/PLAN_MONITOREO.md` |

---

## 10. Resumen de cumplimiento

| Nivel | Normas | Observación |
|---|---|---|
| **Cumplimiento total** | 27000, 27001, 27005, 27034, 27701, 27004 | Documentadas y con evidencia técnica en el repositorio |
| **Cumplimiento parcial** | 27002 | Controles técnicos aplicados; los organizativos y físicos están fuera del alcance |
| **Certificación oficial** | — | No existe certificación externa; el cumplimiento es documental y académico |

### Conteo

| Estado | Cantidad | Porcentaje |
|:--:|:--:|:--:|
| Normas cumplidas | 7 | 100 % del alcance definido |
| Normas del alcance | 7 | — |
| Certificaciones oficiales | 0 | No aplica en entorno académico |

---

## 11. Limitaciones

Este cumplimiento es **documental y técnico a nivel de proyecto académico**. No constituye una certificación oficial por un organismo acreditado. Para una certificación real se requeriría:

1. Auditoría externa por un organismo acreditado.
2. Implementación completa de los 93 controles del Anexo A de ISO 27001.
3. Gestión formal de riesgos con evidencia sostenida.
4. Controles organizativos, físicos y de personas fuera del alcance del software.
5. Mantenimiento continuo del SGSI y revisión periódica.

---

> **Evidencia global:** `docs/ISO_CUMPLIMIENTO.md`, `docs/PLAN_MONITOREO.md`, `docs/PLAN_MANTENIMIENTO.md`, `docs/INFORME_PRUEBAS.md` y los documentos de `docs/iso/`.

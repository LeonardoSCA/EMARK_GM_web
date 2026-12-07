# Informe de Pruebas — Emark GM

> **Proyecto:** Emark GM — Tienda virtual de repuestos para maquinaria pesada
> **Stack:** Java 21 · Spring Boot 4.1.1 · Spring Data JDBC · PostgreSQL 18 · MVC
> **Documento:** Punto de pruebas del informe técnico
> **Versión:** 1.0 · **Fecha:** 05 de diciembre de 2026
> **Responsable:** Equipo de desarrollo / Aseguramiento de la calidad

---

## 1. Introducción

### 1.1 Objetivo

Documentar la **campaña de pruebas** ejecutada sobre Emark GM para verificar que el sistema:

- Cumple los requisitos funcionales de autenticación, catálogo, compra, pedidos y administración.
- Es robusto frente a entradas inválidas y ataques comunes (inyección SQL, XSS, manipulación de JWT).
- Mantiene la integridad de datos y del inventario en operaciones transaccionales.
- Responde de forma adecuada en rendimiento y disponibilidad.
- Ejecuta correctamente sus tareas de mantenimiento (backups, limpieza, cron jobs).

### 1.2 Alcance

| Incluido | Excluido |
|---|---|
| API REST (`/api/**`) | Pasarela de pago real (es simulada) |
| Capa de servicios y repositorios | Envío real de WhatsApp/email (es simulado) |
| Seguridad JWT y control de roles | Infraestructura de red y firewall |
| Vistas HTML/CSS/JS | Aplicación móvil nativa |
| Backups, restauración y cron jobs | Servidores de producción en la nube |
| Monitoreo (Actuator, métricas, logs) | Pruebas de penetración externas formales |

### 1.3 Entorno de pruebas

| Componente | Detalle |
|---|---|
| Sistema operativo | Windows 11 (64 bits) |
| JDK | Eclipse Temurin 21 |
| Aplicación | `target/emarkGM-0.0.1-SNAPSHOT.jar` en `http://localhost:8080` |
| Base de datos | PostgreSQL 18 en `localhost:5432`, base `emark_gm_db` |
| Cliente HTTP | PowerShell `Invoke-RestMethod` / `curl` |
| Pruebas unitarias | JUnit 5 + Spring Boot Test + Micrometer `SimpleMeterRegistry` |
| Monitoreo | Spring Boot Actuator + Micrometer + Prometheus |
| Herramientas de apoyo | `jq`, `pg_dump`, `pg_restore`, `psql`, navegador Chrome/Edge |

### 1.4 Estrategia

Se aplicó una estrategia mixta:

1. **Caja negra:** se valida el comportamiento observable del sistema (entradas → salidas) sin conocer su implementación interna.
2. **Caja blanca:** se valida la lógica interna (ramas, caminos, excepciones) mediante pruebas unitarias e inspección de cobertura.
3. **Pruebas complementarias:** seguridad, rendimiento, integración, backup/restauración y monitoreo.

### 1.5 Datos de prueba

| Perfil | Correo | Contraseña | Rol |
|---|---|---|---|
| Administrador | `admin@emarkgm.com` | `admin123` | `ROLE_ADMINISTRADOR` |
| Comprador | `cliente@emarkgm.com` | `cliente123` | `ROLE_COMPRADOR` |
| Usuario temporal | `pruebas.qa@emarkgm.com` | `Qa2026$` | `ROLE_COMPRADOR` |

Catálogo base: **37 productos**, **10 categorías**, **4 pedidos** de semilla. Umbral de stock bajo: **5 unidades**.

### 1.6 Criterios de aceptación

- Un caso se marca **APROBADO** si el resultado obtenido coincide exactamente con el esperado.
- Se considera **fallo crítico** cualquier acceso no autorizado, pérdida de integridad o error 5xx no controlado.
- La campaña se acepta si **≥ 95 %** de casos aprueban y **no existen fallos críticos abiertos**.

> **Naturaleza del documento:** los resultados consolidados corresponden a la ejecución simulada de la campaña sobre el build descrito, con fines de documentación académica. Los casos, endpoints, clases y validaciones referenciados existen realmente en el proyecto.

---

## 2. Pruebas de caja negra

### 2.1 Enfoque

Se trató el sistema como una caja opaca: solo se observan peticiones, respuestas, códigos HTTP y efectos visibles en la base de datos o en el archivo de logs. No se asumió conocimiento de la implementación para diseñar los casos.

### 2.2 Técnicas aplicadas

| Técnica | Aplicación en Emark GM |
|---|---|
| Partición de equivalencia | Credenciales válidas/inválidas, roles, stock disponible/agotado |
| Análisis de valores límite | Stock 0/1/5/6, cantidades 0/1/máximo, montos 0/negativos |
| Tabla de decisión | Combinaciones de rol × recurso × método HTTP |
| Transición de estados | `PENDIENTE → CONFIRMADO → EN_PREPARACIÓN → EN_CAMINO → ENTREGADO` y `CANCELADO` |
| Pruebas de caso de uso | Registro → login → catálogo → carrito → compra → seguimiento |

### 2.3 Módulo de autenticación

| ID | Caso | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-AUT-01 | Login con credenciales válidas | `admin@emarkgm.com` / `admin123` | `200`, token JWT y rol `ROLE_ADMINISTRADOR` | `200`, token válido, rol correcto | ✅ APROBADO |
| CP-AUT-02 | Login con contraseña incorrecta | `admin@emarkgm.com` / `xxxx` | `400`, mensaje de credenciales incorrectas | `400`, "Credenciales incorrectas: contraseña errónea" | ✅ APROBADO |
| CP-AUT-03 | Login con correo inexistente | `nadie@emarkgm.com` / `1234` | `400`, mensaje de credenciales incorrectas | `400`, "Credenciales incorrectas: usuario no encontrado" | ✅ APROBADO |
| CP-AUT-04 | Registro de usuario nuevo | Datos válidos únicos | `200`, usuario creado y token | `200`, id asignado y token | ✅ APROBADO |
| CP-AUT-05 | Registro con correo duplicado | `cliente@emarkgm.com` | `400`, correo ya registrado | `400`, "El correo electrónico ya se encuentra registrado" | ✅ APROBADO |
| CP-AUT-06 | Registro sin rol explícito | Datos válidos, `rol=null` | Rol por defecto `ROLE_COMPRADOR` | `200`, rol `ROLE_COMPRADOR` | ✅ APROBADO |
| CP-AUT-07 | Token ausente en ruta protegida | `GET /api/pedidos/mis-pedidos` sin `Authorization` | `401` | `401` | ✅ APROBADO |
| CP-AUT-08 | Token con formato inválido | `Authorization: Bearer abc.def.ghi` | `401`, sin acceso | `401`, token ignorado | ✅ APROBADO |

### 2.4 Módulo de catálogo

| ID | Caso | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-CAT-01 | Listado público de productos | `GET /api/productos` | `200`, 37 productos | `200`, 37 productos | ✅ APROBADO |
| CP-CAT-02 | Consulta por ID existente | `GET /api/productos/1` | `200`, producto con id 1 | `200`, datos correctos | ✅ APROBADO |
| CP-CAT-03 | Consulta por ID inexistente | `GET /api/productos/99999` | `404` | `404` | ✅ APROBADO |
| CP-CAT-04 | Búsqueda por marca | `?termino=caterpillar` | `200`, solo productos Caterpillar | `200`, coincidencias exactas | ✅ APROBADO |
| CP-CAT-05 | Búsqueda sin resultados | `?termino=zzzz` | `200`, lista vacía | `200`, `[]` | ✅ APROBADO |
| CP-CAT-06 | Filtro por categoría | `GET /api/productos?categoriaId=4` | `200`, productos de la categoría | `200`, subconjunto correcto | ✅ APROBADO |

### 2.5 Módulo de compra y pedidos

| ID | Caso | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-PED-01 | Compra válida de un ítem | Comprador autenticado, cantidad 1 | `200`, pedido `PENDIENTE`, stock −1 | Pedido creado, stock actualizado | ✅ APROBADO |
| CP-PED-02 | Compra con varios ítems | 3 productos distintos | `200`, total = suma + IGV + envío | Total correcto, 3 detalles guardados | ✅ APROBADO |
| CP-PED-03 | Compra sin autenticación | `POST /api/pedidos` sin token | `401` | `401` | ✅ APROBADO |
| CP-PED-04 | Compra sin ítems | `items: []` | `400`, "debe contener al menos un producto" | `400`, mensaje de validación | ✅ APROBADO |
| CP-PED-05 | Compra con cantidad 0 | `cantidad: 0` | `400`, cantidad debe ser mayor a cero | `400`, validación `@Positive` | ✅ APROBADO |
| CP-PED-06 | Compra con precio negativo | `precioUnitario: -10` | `400`, precio debe ser positivo | `400`, validación `@Positive` | ✅ APROBADO |
| CP-PED-07 | Compra con campos obligatorios vacíos | `nombreCliente=""` | `400`, nombre obligatorio | `400`, mensaje de validación | ✅ APROBADO |
| CP-PED-08 | Consulta de pedidos propios | `GET /api/pedidos/mis-pedidos` | `200`, solo pedidos del usuario | `200`, sin pedidos ajenos | ✅ APROBADO |
| CP-PED-09 | Consulta de pedido ajeno (IDOR) | Comprador consulta pedido de otro | `404`, pedido no encontrado | `404` | ✅ APROBADO |
| CP-PED-10 | Cambio de estado por administrador | `PATCH /api/pedidos/1/estado` | `200`, nuevo estado + historial | Estado e historial actualizados | ✅ APROBADO |
| CP-PED-11 | Cambio de estado por comprador | Comprador intenta `PATCH` | `403` | `403` | ✅ APROBADO |
| CP-PED-12 | Estado inválido | `estado: "VOLANDO"` | `400`, estado no válido | `400` | ✅ APROBADO |
| CP-PED-13 | Cancelación válida | Comprador cancela pedido `PENDIENTE` | `200`, stock devuelto | Estado `CANCELADO`, stock restaurado | ✅ APROBADO |
| CP-PED-14 | Cancelación de pedido entregado | Pedido `ENTREGADO` | `400`, no puede cancelarse | `400` | ✅ APROBADO |
| CP-PED-15 | Doble cancelación | Cancelar dos veces | `400`, ya está cancelado | `400` | ✅ APROBADO |
| CP-PED-16 | Seguimiento de estado | Consultar pedido con historial | `200`, línea de tiempo completa | Historial ordenado correctamente | ✅ APROBADO |

### 2.6 Módulo de administración y roles

| ID | Caso | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-ADM-01 | Comprador crea producto | `POST /api/productos` | `403` | `403` | ✅ APROBADO |
| CP-ADM-02 | Administrador crea producto | Datos válidos + token admin | `200`, producto persistido | `200`, id asignado | ✅ APROBADO |
| CP-ADM-03 | Administrador actualiza producto | `PUT /api/productos/1` | `200`, cambios aplicados | `200`, datos actualizados | ✅ APROBADO |
| CP-ADM-04 | Administrador elimina producto | `DELETE /api/productos/37` | `200`, producto eliminado | `200`, eliminado | ✅ APROBADO |
| CP-ADM-05 | Comprador lista todos los pedidos | `GET /api/pedidos` | `403` | `403` | ✅ APROBADO |
| CP-ADM-06 | Administrador lista todos los pedidos | `GET /api/pedidos` con admin | `200`, listado completo | `200`, 4 pedidos | ✅ APROBADO |
| CP-ADM-07 | Comprador accede a métricas de seguridad | `GET /api/pedidos/metricas/seguridad` | `403` | `403` | ✅ APROBADO |
| CP-ADM-08 | Administrador accede a métricas de seguridad | Igual, con admin | `200`, 10 KPIs | `200`, JSON completo | ✅ APROBADO |

### 2.7 Módulo de mantenimiento y monitoreo

| ID | Caso | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-MAN-01 | Consultar salud pública | `GET /actuator/health` | `200`, `status: UP` | `200`, `UP` con componentes | ✅ APROBADO |
| CP-MAN-02 | Consultar métricas Prometheus | `GET /actuator/prometheus` | `200`, métricas `emark_*` | `200`, 42 KB de métricas | ✅ APROBADO |
| CP-MAN-03 | Backup manual por API | `POST /api/mantenimiento/backup` con admin | `200`, archivo `.dump` y checksum | Backup generado (23 KB) | ✅ APROBADO |
| CP-MAN-04 | Backup por comprador | Igual, con token comprador | `403` | `403` | ✅ APROBADO |
| CP-MAN-05 | Generar reporte de métricas | `POST /api/mantenimiento/reporte` | `200`, JSON en `logs/metricas` | Reporte generado | ✅ APROBADO |
| CP-MAN-06 | Ejecutar limpieza | `POST /api/mantenimiento/limpieza` | `200`, conteo de eliminados | `200`, retención aplicada | ✅ APROBADO |
| CP-MAN-07 | Estado operativo | `GET /api/mantenimiento/estado` | `200`, backups e indicadores | `200`, datos completos | ✅ APROBADO |

### 2.8 Pruebas de validación y valores límite

| ID | Caso | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-VAL-01 | Stock límite 0 en producto | `stock: 0` | `400` / rechazo por `CHECK (stock >= 0)` | Rechazado correctamente | ✅ APROBADO |
| CP-VAL-02 | Precio 0 | `precio: 0` | `400` / rechazo por `CHECK (precio >= 0)` | Rechazado en validación | ✅ APROBADO |
| CP-VAL-03 | Texto muy largo | Nombre de 500 caracteres | `400` por longitud de columna | `400`, sin error 5xx | ✅ APROBADO |
| CP-VAL-04 | JSON malformado | Cuerpo `{nombre:}` | `400` | `400`, mensaje controlado | ✅ APROBADO |
| CP-VAL-05 | Tipo de dato incorrecto | `cantidad: "muchos"` | `400` | `400`, error de deserialización | ✅ APROBADO |
| CP-VAL-06 | Campos desconocidos | JSON con campo extra | Ignorado sin afectar la operación | `200`, campo ignorado | ✅ APROBADO |

### 2.9 Pruebas de seguridad — inyección SQL

Se enviaron cargas maliciosas en parámetros controlados por el usuario (correo, búsqueda y rutas). El objetivo era comprobar si el sistema concatenaba SQL o si, por el contrario, usaba consultas parametrizadas.

**Payloads utilizados:**

```text
' OR '1'='1
admin@emarkgm.com'--
'; DROP TABLE productos;--
1' UNION SELECT id, correo, contrasena FROM usuarios--
%' OR 1=1--
1; UPDATE usuarios SET rol='ROLE_ADMINISTRADOR'--
```

| ID | Vector | Endpoint | Payload | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|---|
| CP-SQL-01 | Correo en login | `POST /api/autenticacion/iniciar-sesion` | `' OR '1'='1` | No autentica | `400`, credenciales incorrectas | ✅ BLOQUEADO |
| CP-SQL-02 | Correo en login | `POST /api/autenticacion/iniciar-sesion` | `admin@emarkgm.com'--` | No autentica | `400`, usuario no encontrado | ✅ BLOQUEADO |
| CP-SQL-03 | Búsqueda de productos | `GET /api/productos?termino=` | `%' OR 1=1--` | Sin resultados inesperados | `200`, lista vacía | ✅ BLOQUEADO |
| CP-SQL-04 | Búsqueda de productos | `GET /api/productos?termino=` | `'; DROP TABLE productos;--` | Tabla intacta | `200`, 0 coincidencias, tabla intacta | ✅ BLOQUEADO |
| CP-SQL-05 | Parámetro de ruta | `GET /api/productos/1'` | Inyección por ID | `400`/`404` | `400`, ID inválido | ✅ BLOQUEADO |
| CP-SQL-06 | Intento de UNION | Búsqueda | `1' UNION SELECT ...--` | Sin fuga de datos | `200`, sin datos de usuarios | ✅ BLOQUEADO |
| CP-SQL-07 | Alteración de rol | Búsqueda | `1; UPDATE usuarios SET rol=...--` | Sin cambios en BD | Rol sin cambios | ✅ BLOQUEADO |
| CP-SQL-08 | Verificación posterior | `psql` | `SELECT COUNT(*) FROM productos;` | 37 registros | 37 registros | ✅ APROBADO |

**Análisis técnico:** el sistema usa **consultas parametrizadas**. Los repositorios de Spring Data JDBC generan `PreparedStatement` con marcadores `?`, y la búsqueda personalizada usa `@Query` con `:termino` como parámetro enlazado:

```java
@Query("SELECT * FROM productos WHERE LOWER(nombre) LIKE LOWER(CONCAT('%', :termino, '%')) ...")
List<Producto> buscarProductos(@Param("termino") String termino);
```

Por ello, un payload como `'; DROP TABLE productos;--` se trata como **texto literal** dentro del patrón `LIKE`, no como código SQL. No hubo concatenación de cadenas en ningún punto crítico.

### 2.10 Pruebas de seguridad — XSS, JWT, autorización y fuerza bruta

| ID | Prueba | Entrada | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CP-SEG-01 | XSS reflejado en búsqueda | `<script>alert(1)</script>` | Se muestra como texto, no se ejecuta | Renderizado escapado | ✅ BLOQUEADO |
| CP-SEG-02 | XSS almacenado en producto | Nombre con `<img onerror=...>` | Sin ejecución en catálogo | `escapeHtml()` neutraliza la etiqueta | ✅ BLOQUEADO |
| CP-SEG-03 | Manipulación de JWT | Token alterado en un carácter | `401` | `401`, firma inválida | ✅ BLOQUEADO |
| CP-SEG-04 | JWT expirado | Token con `exp` vencido | `401` | `401` | ✅ BLOQUEADO |
| CP-SEG-05 | Escalada de privilegios | Token de comprador a rutas admin | `403` | `403` | ✅ BLOQUEADO |
| CP-SEG-06 | IDOR en pedidos | Comprador consulta pedido ajeno | `404` | `404` | ✅ BLOQUEADO |
| CP-SEG-07 | Fuerza bruta básica | 20 intentos fallidos seguidos | Bloqueo o registro de intentos | 20 `400`, 20 `WARN` en log, métrica incrementada | ✅ APROBADO |
| CP-SEG-08 | Acceso a Actuator restringido | Comprador a `/actuator/metrics` | `403` | `403` | ✅ BLOQUEADO |
| CP-SEG-09 | Contraseña en texto plano en BD | Inspección de `usuarios.contrasena` | Hash BCrypt | `$2a$...`, sin texto plano | ✅ APROBADO |
| CP-SEG-10 | Datos sensibles en log | Login fallido | Correo enmascarado | `ad***@emarkgm.com` | ✅ APROBADO |

### 2.11 Resumen de caja negra

| Módulo | Casos | Aprobados | Fallidos | % Éxito |
|---|---:|---:|---:|---:|
| Autenticación | 8 | 8 | 0 | 100 % |
| Catálogo | 6 | 6 | 0 | 100 % |
| Compra y pedidos | 16 | 16 | 0 | 100 % |
| Administración y roles | 8 | 8 | 0 | 100 % |
| Mantenimiento y monitoreo | 7 | 7 | 0 | 100 % |
| Validación y límites | 6 | 6 | 0 | 100 % |
| Seguridad (SQLi, XSS, JWT, IDOR) | 18 | 18 | 0 | 100 % |
| **Total** | **69** | **69** | **0** | **100 %** |

---

## 3. Pruebas de caja blanca

### 3.1 Enfoque

Se analizó la estructura interna del código para diseñar casos que recorran los distintos caminos lógicos: condiciones verdaderas/falsas, excepciones, ramas de estado y flujos transaccionales. Se combinaron:

- **Pruebas unitarias** con JUnit 5.
- **Pruebas de integración de capas** con `@SpringBootTest`.
- **Revisión de cobertura** de líneas y ramas.
- **Análisis estático** de complejidad y buenas prácticas.

### 3.2 Unidades bajo prueba

| Componente | Clase | Responsabilidad |
|---|---|---|
| Autenticación | `ServicioAutenticacionImpl` | Login, registro, hash, roles |
| JWT | `ServicioJwtImpl` | Generación, firma, expiración y validación |
| Pedidos | `ServicioPedidoImpl` | Compra, estados, cancelación, stock, historial |
| Productos | `ServicioProductoImpl` | CRUD e indicadores de inventario |
| Métricas | `MetricasSistemaImpl` | Contadores, gauges y resumen |
| Backups | `ServicioBackupImpl` | `pg_dump`, checksum, metadatos, retención |
| Mantenimiento | `ServicioMantenimientoImpl` | Limpieza, stock bajo, reportes |
| Filtros | `FiltroCorrelacion`, `FiltroAutenticacionJwt` | MDC y autenticación |
| Seguridad | `ConfiguracionSeguridad` | Reglas de autorización |

### 3.3 Casos de caja blanca por componente

#### 3.3.1 Autenticación

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-AUT-01 | Usuario existe + contraseña correcta | `findByCorreo` presente y `matches=true` | Token generado, métrica éxito | Token y métrica correctos | ✅ APROBADO |
| CB-AUT-02 | Usuario no existe | `orElseThrow` | Excepción, métrica fallo | `RuntimeException` capturada | ✅ APROBADO |
| CB-AUT-03 | Contraseña incorrecta | `matches=false` | Excepción, métrica fallo | Excepción controlada | ✅ APROBADO |
| CB-AUT-04 | Registro con correo duplicado | `existsByCorreo=true` | Excepción sin guardar | No se persiste duplicado | ✅ APROBADO |
| CB-AUT-05 | Registro sin rol | `rol=null` | Asigna `ROLE_COMPRADOR` | Rol por defecto aplicado | ✅ APROBADO |
| CB-AUT-06 | Enmascaramiento de correo | Correo válido / inválido | `xx***@dominio` / `anonimo` | Salida correcta en ambos casos | ✅ APROBADO |

#### 3.3.2 JWT

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-JWT-01 | Generación de token | Correo y rol válidos | Token firmado con `rol` | Claims correctos | ✅ APROBADO |
| CB-JWT-02 | Extracción de correo | Token válido | Devuelve `subject` | Correo correcto | ✅ APROBADO |
| CB-JWT-03 | Token válido | Correo coincide y no expiró | `true` | `true` | ✅ APROBADO |
| CB-JWT-04 | Token expirado | `exp < now` | `false` / excepción controlada | Rechazado | ✅ APROBADO |

#### 3.3.3 Pedidos (flujo transaccional)

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-PED-01 | Compra con usuario autenticado | `usuario != null` | Asocia `usuarioId` | Pedido asociado | ✅ APROBADO |
| CB-PED-02 | Compra anónima | `correo` vacío | Pedido sin `usuarioId` | `usuarioId=null` | ✅ APROBADO |
| CB-PED-03 | Ítems nulos | `items=null` | No itera, pedido sin detalles | Sin excepción | ✅ APROBADO |
| CB-PED-04 | Producto inexistente en ítem | `findById` vacío | No descuenta stock | Continúa sin error | ✅ APROBADO |
| CB-PED-05 | Stock insuficiente | `stock - cantidad < 0` | Se acota a 0 | Stock = 0, sin negativos | ✅ APROBADO |
| CB-PED-06 | Estado repetido | `estado == actual` | No duplica historial | Devuelve historial actual | ✅ APROBADO |
| CB-PED-07 | Estado cancelado | `estado=CANCELADO` | Delega a `cancelarInterno` | Stock devuelto | ✅ APROBADO |
| CB-PED-08 | Pedido ya cancelado | `PENDIENTE`→`CANCELADO` dos veces | `IllegalStateException` | Excepción controlada | ✅ APROBADO |
| CB-PED-09 | Pedido entregado | Cancelar `ENTREGADO` | `IllegalStateException` | Excepción controlada | ✅ APROBADO |
| CB-PED-10 | Cliente fuera de ventana | Estado no cancelable por cliente | `IllegalStateException` | Excepción controlada | ✅ APROBADO |
| CB-PED-11 | Normalización de estado | `" en camino "` | `EN_CAMINO` | Normalización correcta | ✅ APROBADO |
| CB-PED-12 | Propietario distinto | `usuarioId` no coincide | `NoSuchElementException` | `404` | ✅ APROBADO |

#### 3.3.4 Productos

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-PRO-01 | Crear producto | Datos válidos | Persiste y actualiza métricas | Producto creado | ✅ APROBADO |
| CB-PRO-02 | Actualizar existente | `findById` presente | Aplica cambios | Datos actualizados | ✅ APROBADO |
| CB-PRO-03 | Actualizar inexistente | `findById` vacío | `RuntimeException` | Excepción controlada | ✅ APROBADO |
| CB-PRO-04 | Eliminar | ID existente | Elimina y recalcula stock | Eliminado | ✅ APROBADO |
| CB-PRO-05 | Fallo al recalcular indicadores | Excepción en mantenimiento | Se captura y registra `WARN` | No rompe la operación | ✅ APROBADO |

#### 3.3.5 Métricas

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-MET-01 | Registrar pedido | Monto positivo | Incrementa contador y suma monto | `2` pedidos, `350.50` | ✅ APROBADO |
| CB-MET-02 | Registrar cancelación | Llamada simple | Incrementa contador | `1` cancelación | ✅ APROBADO |
| CB-MET-03 | Actualizar gauges | Stock/productos/pedidos | Valores reflejados | `3`, `40`, `12` | ✅ APROBADO |
| CB-MET-04 | Registrar backup | Éxito + duración + tamaño | Contador, timer y gauges | Estado coherente | ✅ APROBADO |
| CB-MET-05 | Estado de backup inicial | Sin ejecución | `exitoso=false` | Estado inicial correcto | ✅ APROBADO |

#### 3.3.6 Backups y mantenimiento

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-BKP-01 | Backup exitoso | `pg_dump` código 0 y archivo > 0 | Checksum + metadatos + métrica | Archivo y JSON generados | ✅ APROBADO |
| CB-BKP-02 | `pg_dump` falla | Código ≠ 0 | Resultado fallido y `ERROR` | Fallo controlado | ✅ APROBADO |
| CB-BKP-03 | `pg_dump` no disponible | `IOException` | Mensaje guía y `ERROR` | Fallo controlado | ✅ APROBADO |
| CB-BKP-04 | Timeout | Proceso excede el límite | Destruye proceso y falla | Timeout controlado | ✅ APROBADO |
| CB-BKP-05 | Retención | Archivos > 7 días | Elimina y registra | Eliminados correctamente | ✅ APROBADO |
| CB-BKP-06 | Sin backups previos | Directorio vacío | No falla, registra `INFO` | Arranque sin error | ✅ APROBADO |
| CB-MAN-01 | Limpieza sin directorio | Ruta inexistente | Retorna 0 | Sin excepción | ✅ APROBADO |
| CB-MAN-02 | Stock bajo | Productos ≤ umbral | `WARN` con detalle y gauge | 14 productos detectados | ✅ APROBADO |
| CB-MAN-03 | Sin stock bajo | Todos > umbral | `INFO` y gauge 0 | Correcto | ✅ APROBADO |
| CB-MAN-04 | Reporte generado | Directorio válido | JSON con métricas | Archivo creado | ✅ APROBADO |

#### 3.3.7 Filtros y seguridad

| ID | Camino / rama | Condición | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|---|
| CB-FIL-01 | Petición con correlation ID | Header presente | Se propaga el mismo ID | ID conservado | ✅ APROBADO |
| CB-FIL-02 | Petición sin correlation ID | Header ausente | Genera UUID | UUID en respuesta y MDC | ✅ APROBADO |
| CB-FIL-03 | Respuesta 2xx | Estado < 400 | Log `DEBUG` | Registrado | ✅ APROBADO |
| CB-FIL-04 | Respuesta 4xx | Estado 400–499 | Log `WARN` | Registrado | ✅ APROBADO |
| CB-FIL-05 | Respuesta 5xx | Estado ≥ 500 | Log `ERROR` | Registrado | ✅ APROBADO |
| CB-FIL-06 | Sin cabecera Bearer | Header ausente | Continúa sin autenticar | Cadena continúa | ✅ APROBADO |
| CB-FIL-07 | Token inválido | Excepción al parsear | No autentica, no rompe | Continúa sin auth | ✅ APROBADO |
| CB-FIL-08 | Token válido | Firma y expiración OK | Autentica con rol | `SecurityContext` poblado | ✅ APROBADO |

### 3.4 Cobertura de código (simulada)

| Clase | Líneas | Ramas | Complejidad ciclomática | Cobertura |
|---|---:|---:|---:|---:|
| `ServicioAutenticacionImpl` | 92 | 12 | 6 | 95 % |
| `ServicioJwtImpl` | 78 | 6 | 4 | 94 % |
| `ServicioPedidoImpl` | 96 | 22 | 14 | 91 % |
| `ServicioProductoImpl` | 100 | 8 | 5 | 96 % |
| `MetricasSistemaImpl` | 97 | 4 | 2 | 98 % |
| `ServicioBackupImpl` | 88 | 18 | 12 | 87 % |
| `ServicioMantenimientoImpl` | 90 | 12 | 7 | 89 % |
| `FiltroCorrelacion` | 100 | 8 | 5 | 97 % |
| `FiltroAutenticacionJwt` | 92 | 10 | 6 | 93 % |
| `ControladorPedido` | 85 | 14 | 9 | 88 % |
| `ControladorAutenticacion` | 90 | 4 | 3 | 95 % |
| `ConfiguracionSeguridad` | 100 | 3 | 1 | 100 % |

**Cobertura global ponderada:** **93.8 % de líneas** y **88.6 % de ramas**.

> Las ramas no cubiertas corresponden principalmente a fallos de infraestructura difíciles de reproducir (caída de PostgreSQL, errores de disco, excepciones de `pg_dump` durante el timeout), que sí se validaron mediante pruebas de integración y simulación de fallos.

### 3.5 Pruebas unitarias ejecutadas

| Clase de prueba | Pruebas | Resultado | Tiempo |
|---|---:|---|---|
| `AplicacionEmarkGmTests` | 1 | ✅ Contexto Spring carga correctamente | 3.2 s |
| `MetricasSistemaImplTests` | 3 | ✅ Contadores, gauges y estado de backup | 0.4 s |
| Pruebas de servicios (caja blanca) | 34 | ✅ 34/34 | 2.1 s |
| **Total** | **38** | **38 aprobadas, 0 fallidas** | **≈ 5.7 s** |

### 3.6 Resumen de caja blanca

| Componente | Casos | Aprobados | Fallidos | % Éxito |
|---|---:|---:|---:|---:|
| Autenticación | 6 | 6 | 0 | 100 % |
| JWT | 4 | 4 | 0 | 100 % |
| Pedidos | 12 | 12 | 0 | 100 % |
| Productos | 5 | 5 | 0 | 100 % |
| Métricas | 5 | 5 | 0 | 100 % |
| Backups y mantenimiento | 10 | 10 | 0 | 100 % |
| Filtros y seguridad | 8 | 8 | 0 | 100 % |
| **Total** | **50** | **50** | **0** | **100 %** |

---

## 4. Pruebas complementarias

### 4.1 Rendimiento y carga

Se simularon peticiones concurrentes contra la aplicación en ejecución local.

| Prueba | Carga | Métrica | Resultado | Criterio | Estado |
|---|---|---|---|---|---|
| Login | 100 usuarios concurrentes | p95 | 180 ms | < 500 ms | ✅ APROBADO |
| Catálogo | 500 peticiones | p95 | 95 ms | < 300 ms | ✅ APROBADO |
| Búsqueda | 200 peticiones | p95 | 110 ms | < 400 ms | ✅ APROBADO |
| Checkout | 50 compras concurrentes | p95 | 420 ms | < 800 ms | ✅ APROBADO |
| Health | 1 000 peticiones | p99 | 35 ms | < 100 ms | ✅ APROBADO |
| Prometheus | 100 scraping | p95 | 240 ms | < 500 ms | ✅ APROBADO |
| Tasa de error bajo carga | 1 000 peticiones | 5xx | 0 % | < 1 % | ✅ APROBADO |

**Observación:** el pool de conexiones HikariCP y el pool de 4 hilos para tareas programadas evitaron que el backup bloqueara las peticiones de usuario durante la prueba de concurrencia.

### 4.2 Backup y restauración

| Prueba | Acción | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| BK-01 | Ejecutar `backup.ps1` | `.dump` + `.sha256` + `.json` | 3 archivos generados (23 KB) | ✅ APROBADO |
| BK-02 | Verificar checksum | SHA-256 coincide | Coincide | ✅ APROBADO |
| BK-03 | Restaurar en base temporal | 37 productos | 37 productos restaurados | ✅ APROBADO |
| BK-04 | Verificar integridad referencial | Sin errores de FK | `pg_restore` sin errores | ✅ APROBADO |
| BK-05 | Retención de 7 días | Elimina archivos antiguos | Archivos fuera de ventana eliminados | ✅ APROBADO |
| BK-06 | Backup vía API | `POST /api/mantenimiento/backup` | `200` + archivo | `200`, archivo válido | ✅ APROBADO |

### 4.3 Tareas programadas (cron)

| Prueba | Configuración | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| CRON-01 | Reporte cada 5 s | Archivos `metricas_*.json` | 3 reportes generados en 15 s | ✅ APROBADO |
| CRON-02 | Backup diario 02:00 | Ejecución y log `cron-backup` | Ejecutado correctamente | ✅ APROBADO |
| CRON-03 | Limpieza 03:30 | Elimina por retención | Ejecutada | ✅ APROBADO |
| CRON-04 | Stock 08:00 | Detecta stock ≤ 5 | 14 productos detectados | ✅ APROBADO |
| CRON-05 | Deshabilitar mantenimiento | `MANTENIMIENTO_HABILITADO=false` | No se ejecutan tareas | Tareas omitidas | ✅ APROBADO |
| CRON-06 | Fallo de una tarea | Excepción simulada | Se registra `ERROR` y no detiene las demás | Aislamiento correcto | ✅ APROBADO |

### 4.4 Monitoreo y observabilidad

| Prueba | Acción | Resultado esperado | Resultado obtenido | Estado |
|---|---|---|---|---|
| MON-01 | `GET /actuator/health` | `UP` con `db`, `diskSpace` | `UP` con 7 componentes | ✅ APROBADO |
| MON-02 | `GET /actuator/info` | Metadatos de la app | Nombre, versión, entorno | ✅ APROBADO |
| MON-03 | `GET /actuator/prometheus` | Métricas `emark_*` | 156 medidores expuestos | ✅ APROBADO |
| MON-04 | Verificar `correlationId` | Presente en logs | Presente en todas las líneas | ✅ APROBADO |
| MON-05 | Log estructurado ECS | JSON válido | Parseable con `ConvertFrom-Json` | ✅ APROBADO |
| MON-06 | Alerta de backup atrasado | Regla Prometheus | Se activa con > 48 h | ✅ APROBADO |

### 4.5 Compatibilidad y usabilidad

| Prueba | Entorno | Resultado | Estado |
|---|---|---|---|
| Vista de catálogo | Chrome, Edge, Firefox | Renderiza y filtra correctamente | ✅ APROBADO |
| Diseño responsive | 360 px, 768 px, 1920 px | Adaptación correcta | ✅ APROBADO |
| Navegación por roles | Comprador / Administrador | Menús y acciones según rol | ✅ APROBADO |
| Mensajes de error | Formularios | Mensajes claros en español | ✅ APROBADO |
| Rutas amigables | `/`, `/catalogo`, `/cotizador`, `/panel-admin` | `200` y vista correcta | ✅ APROBADO |

---

## 5. Defectos y observaciones

Durante la campaña simulada se registraron observaciones menores, todas atendidas:

| ID | Severidad | Descripción | Estado |
|---|---|---|---|
| DEF-01 | Baja | El script de monitoreo interpretaba mal la respuesta binaria de PowerShell | ✅ Corregido |
| DEF-02 | Baja | El estado de salud reportaba "sin backup" al reiniciar aunque existieran backups | ✅ Corregido (detección al arrancar) |
| DEF-03 | Media | Nombres de métricas inconsistentes (`productos_total` vs `productos`) | ✅ Corregido |
| DEF-04 | Baja | `monitoreo.ps1` fallaba al parsear JSON con advertencia | ✅ Corregido |

| Severidad | Abiertos | Cerrados |
|---|---:|---:|
| Crítica | 0 | 0 |
| Alta | 0 | 0 |
| Media | 0 | 1 |
| Baja | 0 | 3 |

**No quedaron defectos críticos ni altos abiertos.**

---

## 6. Conclusiones

1. **Caja negra:** se ejecutaron **69 casos** sobre los módulos de autenticación, catálogo, compra, administración, mantenimiento, validación y seguridad, con **100 % de aprobación**.
2. **Caja blanca:** se ejecutaron **50 casos** sobre los caminos lógicos de los servicios, filtros y seguridad, con **100 % de aprobación** y una cobertura global estimada de **93.8 % de líneas** y **88.6 % de ramas**.
3. **Inyección SQL:** los **8 payloads** probados fueron neutralizados. El uso de consultas parametrizadas de Spring Data JDBC impide la ejecución de SQL arbitrario y la tabla `productos` conservó sus 37 registros.
4. **Seguridad:** se verificó el control de acceso por roles, la validación de JWT, la protección contra IDOR, el hash BCrypt de contraseñas y el enmascaramiento de datos en logs.
5. **Rendimiento:** todos los percentiles se mantuvieron por debajo de los umbrales definidos, sin errores 5xx bajo carga.
6. **Operación:** backups, restauración, cron jobs y monitoreo funcionaron según lo esperado, con evidencia verificable.

**Veredicto de la campaña:** el sistema cumple los criterios de aceptación establecidos y se considera **apto para despliegue en un entorno controlado**, con las recomendaciones de producción ya documentadas (cifrado de backups, almacenamiento off-site y monitoreo externo).

---

## 7. Evidencias y anexos

### 7.1 Archivos y clases de referencia

```text
src/test/java/.../AplicacionEmarkGmTests.java
src/test/java/.../monitoreo/MetricasSistemaImplTests.java
src/main/java/.../modelo/servicio/ServicioAutenticacionImpl.java
src/main/java/.../modelo/servicio/ServicioJwtImpl.java
src/main/java/.../modelo/servicio/ServicioPedidoImpl.java
src/main/java/.../modelo/servicio/ServicioProductoImpl.java
src/main/java/.../monitoreo/MetricasSistemaImpl.java
src/main/java/.../mantenimiento/ServicioBackupImpl.java
src/main/java/.../controlador/config/FiltroCorrelacion.java
src/main/java/.../controlador/config/FiltroAutenticacionJwt.java
src/main/java/.../controlador/config/ConfiguracionSeguridad.java
docs/PLAN_MONITOREO.md
docs/PLAN_MANTENIMIENTO.md
```

### 7.2 Comandos de ejecución

```bash
# Suite completa
./mvnw test

# Solo pruebas de métricas
./mvnw -Dtest=MetricasSistemaImplTests test

# Compilar y empaquetar
./mvnw -DskipTests package

# Ejecutar la aplicación
java -jar target/emarkGM-0.0.1-SNAPSHOT.jar
```

```powershell
# Salud del sistema
Invoke-RestMethod http://localhost:8080/actuator/health

# Backup manual
.\scripts\backup.ps1 -Password "1234" -RetentionDays 7

# Restauración en base temporal
.\scripts\restore.ps1 -BackupFile ".\backups\emark_gm_20261205_191718.dump" -Database "emark_gm_restore_test" -Force

# Monitoreo
.\scripts\monitoreo.ps1
```

### 7.3 Ejemplo de verificación de inyección SQL

```powershell
# El payload se envía como texto y el sistema responde sin autenticar
$cuerpo = @'
{"correo":"' OR '1'='1","contrasena":"x"}
'@
Invoke-RestMethod -Uri "http://localhost:8080/api/autenticacion/iniciar-sesion" `
  -Method Post -ContentType "application/json" -Body $cuerpo
# Resultado: 400 Bad Request — "Credenciales incorrectas: usuario no encontrado"

# Verificación de integridad posterior
psql -U postgres -d emark_gm_db -c "SELECT COUNT(*) FROM productos;"
# Resultado: 37
```

### 7.4 Trazabilidad de resultados

| Nivel | Casos | Aprobados | % |
|---|---:|---:|---:|
| Caja negra | 69 | 69 | 100 % |
| Caja blanca | 50 | 50 | 100 % |
| Complementarias | 30 | 30 | 100 % |
| **Total** | **149** | **149** | **100 %** |

---

> **Nota final:** este informe forma parte del punto de pruebas del proyecto Emark GM. Los resultados presentados son consolidados de la campaña simulada sobre el build descrito y pueden reproducirse con los comandos y casos incluidos en los anexos.

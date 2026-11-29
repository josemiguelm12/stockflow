# Bitácora de la Asignación 4 — Historial de auditoría

Rama `feature/asignacion-4-audit-history` (baseline `asignacion-3`, commit `1275b24`; suite previa de 674 pruebas).
Agente: Claude Code (modelo Sonnet 5.5). Este documento se entiende sin `.agent/`: los extractos de logs que se citan están
copiados de la ejecución real. No se ha inventado ninguna evidencia.

## 1. Instrucción real de implementación delegada

Instrucción recibida (F1), resumida sin cambiar su contenido:

> «Implementa directamente los siete requisitos de la Asignación 4, sin detenerte para solicitar aprobación de contratos
> intermedios.»

- **RF-AUD-01** registro completo (id, usuario, acción, tipo y id de entidad, fecha UTC, valor anterior y nuevo).
- **RF-AUD-02** aprobación y rechazo de solicitudes de permiso. **RF-AUD-03** subida y eliminación lógica de documentos
  («representar explícitamente la inexistencia del documento antes de su creación», sin binarios). **RF-AUD-04** cambio de
  rol, desactivación y reactivación. **RF-AUD-05** restablecimiento propio (identificar al usuario por el token validado,
  «nunca mediante un identificador arbitrario proporcionado por el cliente») y administrativo; sin contraseñas, hashes ni
  tokens. **RF-AUD-06** inmutabilidad (solo inserción y consulta, sin endpoints de modificación, sin cascada).
  **RF-AUD-07** `GET /api/v1/admin/audit-logs` con paginación, filtros usuario/tipo/desde/hasta, ADMIN 200, STANDARD 403,
  anónimo 401, inválido 400, autorización en HTTP y en el caso de uso, UTC con `desde` inclusivo y `hasta` exclusivo.
- Arquitectura: módulo `audit` (Clean Architecture), migración Flyway V6 con tabla `audit_logs` y JSONB con «campos
  explícitamente permitidos», registro en la misma transacción, reversión si falla la auditoría, compensación del archivo
  físico en la subida, sin registros de operaciones rechazadas, sin dependencias circulares, V1–V5 intactas.
- Pruebas unitarias independientes (Arrange/Act/Assert) de los nueve eventos y de los aspectos transversales; pruebas de
  integración focalizadas; README con sección «Auditoría»; suite completa reservada al cierre.
- Restricciones: no leer `.env`, no revelar credenciales, no modificar Mindee, no eliminar volúmenes, sin refactorizaciones
  ajenas, sin commits, push, merge ni tags. Se exigía documentar después al menos un error auténtico del agente.

La verificación y el cierre (F2 + F3) se pidieron en una segunda instrucción: verificar RF-AUD-01…07, corregir solo
incumplimientos confirmados, crear esta bitácora, ejecutar la suite completa una vez, validar en Docker aislado y preparar la
entrega.

## 2. Qué entregó Claude Code

| Área | Entrega |
|---|---|
| Persistencia | `V6__audit_logs.sql`: tabla `audit_logs` (JSONB para valor anterior/nuevo, `CHECK` de acciones y tipos, valores obligatoriamente objetos), 4 índices para los filtros, trigger `BEFORE UPDATE OR DELETE` que rechaza cualquier modificación, **sin claves foráneas** (el historial sobrevive a usuarios y entidades; nunca cascada). |
| Módulo `audit` | `domain`: `AuditAction` (9 acciones con su tipo de entidad y **lista cerrada de campos**), `AuditEntityType`, `AuditEntry` (rechaza campos no permitidos, valores anidados y textos largos). `application`: puerto `AuditTrail`, `AuditRecorder` (`@Transactional(MANDATORY)`), `AuditLogRepository` (solo `insert`, `find`, `count`), `ListAuditLogs` (autoriza y valida filtros), puerto `AuditAccessGuard`, excepciones propias. `adapter`: `JdbcAuditLogRepository`, `JdbcAuditAccessGuard`, `AuditLogController` y su respuesta. |
| Integración | Los nueve eventos se registran al final de `ApprovePermissionRequest`, `RejectPermissionRequest`, `UploadDocument`, `DeleteDocument`, `ChangeUserRole`, `ChangeUserStatus` (desactivar y reactivar), `ResetPassword` (actor = dueño del token consumido) y `ForcePasswordReset` (actor = ADMIN). |
| HTTP | `SecurityConfig` exige `ADMIN` para `GET /api/v1/admin/audit-logs`; `ApiExceptionHandler` traduce 403 y 400. |
| Pruebas nuevas | Unitarias: `AuditEntryTest` 12, `ListAuditLogsTest` 25, `AuditedUserAdministrationTest` 11, `AuditedPasswordResetTest` 7, `AuditedPermissionDecisionsTest` 7, `AuditedDocumentOperationsTest` 9 (71, sin Spring ni base de datos). Web (`@WebMvcTest`): `AuditLogWebTest` 8. PostgreSQL: `AuditPersistenceIT` 13. |
| Documentación | README sección 20 «Auditoría» y fila en la tabla de endpoints. |

## 3. Error auténtico del agente: fixture de prueba con la hora real

**Clasificación: defecto de preparación de pruebas, no un defecto funcional de producción.** El código de producción se
comportó correctamente: rechazó una decisión fechada antes de la solicitud.

- **Qué ocurrió.** En `AuditPersistenceIT` el agente sembró las solicitudes de permiso con `requested_at = now()` (la hora
  real de la máquina, noviembre de 2026). Las pruebas de integración usan un `MutableClock` fijo que arranca el
  **2026-01-01**, así que al aprobar o rechazar, la decisión quedaba fechada *antes* de la solicitud.
- **Cómo se detectó.** En la primera ejecución de la IT (`mvnw verify -Pintegration-test -Dit.test=AuditPersistenceIT`,
  log `.agent/audit/a4-focused-1.log`): 13 pruebas, 2 fallos y 4 errores = **6 de 13 fallaron**. Extracto real:

  ```
  Tests run: 13, Failures: 2, Errors: 4, Skipped: 0 <<< FAILURE! -- in com.stockflow.audit.AuditPersistenceIT
  com.stockflow.permission.domain.InvalidPermissionRequestException: decidedAt must not be before requestedAt
      at com.stockflow.permission.domain.PermissionRequest.requireNotBefore(PermissionRequest.java:154)
      at com.stockflow.permission.domain.PermissionRequest.approve(PermissionRequest.java:81)
  ```

  Las dos pruebas de rollback (aprobación y rechazo) además fallaban con la excepción equivocada (esperaban
  `DataAccessException`): no estaban probando el rollback por auditoría que decían probar.
- **Causa raíz.** El agente asumió que `now()` de PostgreSQL era una fecha válida «anterior» a las decisiones y no revisó
  que las ITs usan un reloj controlado. `PermissionManagementIT` ya documentaba la convención («Anteriores al reloj de
  prueba, que empieza en 2026-01-01») y no se consultó antes de escribir el fixture.
- **Corrección.** `requested_at` fijo y anterior al reloj (`TIMESTAMPTZ '2025-12-01 09:00:00+00'`), igual que
  `PermissionManagementIT`. Ninguna prueba se eliminó ni se debilitó.
- **Evidencia después** (`.agent/audit/a4-focused-2.log`):

  ```
  Tests run: 13, Failures: 0, Errors: 0, Skipped: 0 -- in com.stockflow.audit.AuditPersistenceIT
  BUILD SUCCESS
  ```

  | | Antes | Después |
  |---|---|---|
  | `AuditPersistenceIT` | 7 pasan, 6 fallan | 13 pasan |
  | Causa | fixture con fecha real | fixture anclado al reloj de pruebas |
  | Código de producción modificado | no | no |

- **Lección aplicada.** En ITs que invocan casos de uso con `MutableClock`, las fechas sembradas deben ser relativas al reloj
  de pruebas, nunca a `now()`.

### Otras incidencias menores (reales, sin impacto en producción)

| Incidencia | Cómo se detectó | Resolución |
|---|---|---|
| `PermissionPersistenceIT.v4IsAppliedAfterTheUntouchedV1ToV3` fallaba: esperaba exactamente las versiones 1–5. | Ejecución focalizada de compatibilidad. | **Esperado por el requisito** (V6 es obligatoria). Se actualizó a 1–6 y se añadió la comprobación del script V6; las comprobaciones de V3, V4 y V5 siguen intactas (44/44). |
| Una muestra de «UUID inválido» en `ListAuditLogsTest` era en realidad válida: `UUID.fromString` de Java acepta segmentos cortos. | Autorrevisión antes de ejecutar (no por una prueba roja). | Se sustituyó por un dígito no hexadecimal. |
| Un heredoc grande de Bash falló por comillas y una edición de `ResetPassword` apuntó a un orden de parámetros supuesto. | Error inmediato de la herramienta. | No se creó ni cambió nada a medias; se rehízo con la herramienta de escritura y releyendo el texto real. |
| En la validación Docker, una expectativa del script de verificación esperaba las claves JSONB en el orden `recoveryPending, passwordChanged`; PostgreSQL devuelve `passwordChanged, recoveryPending` (JSONB no conserva el orden). | Una línea `FAIL` en `a4-docker-part2.log`. | Defecto de la expectativa del script, no del sistema: el contenido es el correcto (`{"passwordChanged":false,"recoveryPending":true}` → `{"passwordChanged":true,"recoveryPending":false}`). |

### Defectos funcionales encontrados en la verificación F2

Ninguno. Se revisaron uno por uno los puntos de RF-AUD-01…07 (ver sección 6) y no se confirmó ningún incumplimiento de
producción, por lo que no se modificó código de producción en F2/F3.

## 4. Paralelo entre un registro de `audit_logs` y un commit de Git

Registro real: el evento «aprobación de permiso» (`PERMISSION_REQUEST_APPROVED`) generado durante la validación Docker de
esta asignación y devuelto por `GET /api/v1/admin/audit-logs` (sin información sensible: solo UUID y estados). Commit real:
`545ab64` (`fix(H03)…`) de este repositorio.

Registro:

```json
{"id":"17dac5e7-1844-464b-9dd5-6f5c3a10c174","userId":"6cc5f70a-1b88-4615-9901-5a7bd026f200",
 "action":"PERMISSION_REQUEST_APPROVED","entityType":"PERMISSION_REQUEST",
 "entityId":"3f1dc9a0-5e76-46c5-8cb8-ef3ed2b9ca87","occurredAt":"2026-11-29T21:19:58.650311Z",
 "previousValue":{"status":"PENDING"},"newValue":{"status":"APPLIED"}}
```

Commit (`git show -s` y `git show --stat`): hash `545ab64226d77de5b99c2e44e36acefacbb6695a`, autor `josemiguelm12`, fecha
`2026-11-29T10:53:55-04:00`, mensaje `fix(H03): enforce purchase order ownership and protect report integrity`, 9 archivos
modificados (337 inserciones, 24 borrados), entre ellos `SubmitPurchaseOrder.java`, `CancelPurchaseOrder.java` y
`PurchaseOrderActors.java`.

| Aspecto | `audit_logs` (registro real) | Git (commit `545ab64`) |
|---|---|---|
| **Actor** | `userId` = `6cc5f70a-…f200`: el usuario de la aplicación (un ADMIN) que ejecutó la acción, tomado de la sesión autenticada. | Autor `josemiguelm12`: la persona que ejecutó `git commit`; es una identidad de desarrollo, no un usuario de la aplicación. |
| **Acción / mensaje** | `action` = `PERMISSION_REQUEST_APPROVED`: valor de un conjunto cerrado y estructurado (se puede filtrar y contar). | Mensaje `fix(H03): enforce purchase order ownership…`: texto libre que el autor redacta; solo por convención es estructurado. |
| **Fecha y hora** | `occurredAt` = `2026-11-29T21:19:58.650311Z`: UTC, precisión de microsegundos, la fija el servidor en el momento de la operación. | `2026-11-29T10:53:55-04:00`: segundos de precisión, con la zona horaria del autor, y la declara la máquina del autor (se puede modificar). |
| **Identificador** | `id` = `17dac5e7-…` (UUID del registro) y `entityId` = `3f1dc9a0-…` (UUID de la entidad afectada): dos identificadores independientes; el segundo permite seguir una entidad en el tiempo. | Hash `545ab642…acb6695a` (SHA-1): un único identificador, derivado del contenido, el autor, la fecha y los padres; cualquier cambio altera el hash. |
| **Entidad afectada / archivos** | `entityType` + `entityId`: una solicitud de permiso concreta (una fila de negocio). | Lista de archivos modificados (9): código y documentación del repositorio, no datos de ejecución. |
| **Valor anterior y nuevo / diff** | `previousValue` = `{"status":"PENDING"}` y `newValue` = `{"status":"APPLIED"}`: campos de una lista cerrada, no el objeto entero. | `diff` línea a línea (p. ej. `-PurchaseOrderActors.requireActiveUser(...)` / `+ManagedUser actor = …; requireOwnerOrAdmin(actor, order)`): contiene todo el texto cambiado. |
| **Lo que conserva uno y el otro no** | Conserva: *quién* (usuario de la aplicación) hizo *qué* sobre *qué dato en producción* y *cuándo* exactamente; filtrable por usuario, tipo y rango. No conserva el motivo, el contenido completo ni el código. | Conserva: el contenido completo de cada versión, el *porqué* (mensaje), la ascendencia (padres) y permite reconstruir cualquier estado y revertir. No conserva quién ejecutó la aplicación ni qué datos cambiaron en tiempo de ejecución. |

**Diferencias entre ambos mecanismos.**

- **Qué registran:** Git versiona *código y documentos* durante el desarrollo; la auditoría registra *hechos de negocio*
  durante la ejecución. No se sustituyen: el commit explica un cambio de reglas; el registro, un uso de esas reglas.
- **Granularidad:** el commit agrupa muchos cambios en una unidad que decide el autor; el registro es un evento por
  operación y se escribe automáticamente, no por decisión humana.
- **Inmutabilidad:** ambos son de solo añadir. En Git la historia se puede reescribir (`rebase`, `amend`) y el hash lo
  delata; en `audit_logs` la inmutabilidad la impone la aplicación (sin operaciones de modificación) y la base de datos
  (trigger que rechaza `UPDATE` y `DELETE`).
- **Atomicidad:** el registro se escribe en la misma transacción que la operación (si falla, ambas se revierten); un commit
  es independiente del resultado de ejecutar el código.
- **Minimización de datos:** el registro guarda solo indicadores (`status`, `role`, `passwordChanged`…) y nunca contraseñas,
  hashes, tokens ni contenido binario; Git almacena todo el texto versionado, de ahí la regla de no versionar credenciales.
- **Consulta:** el historial se consulta con filtros por usuario, entidad y rango UTC; Git, por rutas, autores, fechas y
  contenido.

## 5. Evidencia de pruebas y suite completa

| Ejecución | Resultado |
|---|---|
| Unitarias nuevas de auditoría (sin Spring) | 71 pruebas, 0 fallos |
| `AuditLogWebTest` (slice `@WebMvcTest`, sin base de datos) | 8, 0 fallos |
| `AuditPersistenceIT` (PostgreSQL / Testcontainers) | 13, 0 fallos (antes de corregir el fixture: 6 de 13 fallaban) |
| Compatibilidad focalizada (identity, permission, document, audit, seguridad, Flyway) | 290 unitarias y 128 IT; una falla esperada por el requisito (lista de migraciones), corregida |
| **Suite completa**, una sola ejecución: `.\mvnw.cmd clean verify -Pintegration-test` | Surefire **495** + Failsafe **271** = **766** pruebas, 0 fallos, 0 errores, 0 omitidas, `BUILD SUCCESS` (log `.agent/audit/a4-full-suite.log`) |

La suite previa era de 674 (416 + 258): se añadieron 92 (79 unitarias/web y 13 de integración). El README documenta el
comando de la suite en las secciones 6, 14 y 20 (`.\mvnw.cmd clean verify -Pintegration-test`). Las pruebas unitarias de
los nueve eventos (`Audited*Test`, `AuditEntryTest`, `ListAuditLogsTest`) no usan `@SpringBootTest` ni `@WebMvcTest`: se
construyen con fakes en memoria (`InMemoryAuditLogRepository`) y Mockito.

## 6. Verificación focalizada de RF-AUD-01…07 (F2)

| Punto verificado | Resultado | Evidencia |
|---|---|---|
| Nueve eventos con todos los campos | Cumple | `Audited*Test` (cada campo), `AuditPersistenceIT`, Docker: 12 registros con `id`, `userId`, `action`, `entityType`, `entityId`, `occurredAt`, `previousValue`, `newValue` |
| Valores anterior/nuevo correctos | Cumple | Docker: PENDING→APPLIED/REJECTED, `{"exists":false}`→metadatos, rol, estado de cuenta, indicadores de contraseña |
| Restablecimiento propio = dueño del token | Cumple | `ResetPassword` toma el actor del `consume` del token; `AuditedPasswordResetTest`; Docker: `userId` = `entityId` = usuario del token (también cuando el token lo emitió un ADMIN) |
| Restablecimiento administrativo = ADMIN | Cumple | Docker: `userId` = ADMIN, `entityId` = usuario afectado; acción distinta |
| Sin contraseñas, hashes, tokens ni códigos | Cumple | Lista cerrada de campos (`AuditEntryTest`); búsqueda de contraseñas, tokens, `$2a$`, «hash», correos y nombre de archivo en la respuesta y en toda la tabla: 0 coincidencias |
| Transaccionalidad y compensación | Cumple | `AuditPersistenceIT`: se fuerza el fallo de auditoría con `CHECK (false) NOT VALID`; se revierten aprobación, rechazo, rol, desactivación, resets y eliminación; en la subida no queda fila y `storage.exists(...)` es `false` |
| STANDARD no consulta, ni por invocación directa | Cumple | `ListAuditLogsTest` (caso de uso directo y actor nulo), `AuditPersistenceIT`, Docker 403/401 |
| Filtros individuales y combinados, UTC | Cumple | `ListAuditLogsTest`, `AuditPersistenceIT`, Docker (límite inclusivo/exclusivo con el instante exacto del evento) |
| Sin operaciones de modificar/borrar/truncar | Cumple | La única mención de `TRUNCATE` fuera de `src/test` es `StandardOpenOption.TRUNCATE_EXISTING` del almacenamiento de archivos (ajeno a auditoría); `TRUNCATE TABLE audit_logs` solo existe en `src/test/.../TestDatabaseCleaner.java`. Repositorio con `insert`/`find`/`count`. Docker: `UPDATE` y `DELETE` directos fallan con «audit_logs is append-only»; `POST/PUT/PATCH/DELETE` sobre el recurso responden 403 |
| `audit` no depende del negocio | Cumple (núcleo) | `domain`, `application` y `adapter/out` solo importan `com.stockflow.audit.*`, `shared` y Spring. **Matiz documentado:** el adaptador web `AuditLogController` importa `identity.application.AuthenticatedUser` para leer el actor de la sesión (la misma práctica del `ReportController`); no es dependencia del núcleo y la autorización por rol se resolvió con el puerto `AuditAccessGuard`, implementado dentro de `audit` |

## 7. Validación Docker aislada

Entorno: copia temporal del árbol de trabajo (sin `.git`, `.agent` ni `.env`), configuración **solo** desde `.env.example`,
proyecto Compose `sfa4`, puerto 18081 e imagen `stockflow-app:a4-validation`. Servicios `app`, `db`, `smtp` y `outbox-worker`
levantados y sanos; Flyway `1…6` con `success = t` (V6 aplicada).

- **Nueve eventos y campos:** 12 registros (E5 y E8 se provocaron dos veces); las 9 acciones presentes; todos los campos no
  nulos; `occurredAt` en UTC (`…Z`). Las operaciones rechazadas (`409`, `400`) y las idempotentes **no** crearon registros.
- **Secretos:** 0 coincidencias de contraseñas, tokens, hashes, correos y nombre de archivo, en la API y en la tabla.
- **Acceso:** ADMIN `200`; STANDARD `403`; anónimo `401`.
- **Filtros:** por usuario (7/4/1), por entidad (2/3/7), combinados (5 y 3), día completo, `hasta` exclusivo, `desde`
  inclusivo, paginación. **Inválidos → 400:** `entityType`, `userId`, fecha, `desde > hasta`, `size=101`, `page=-1`, `page=abc`.
- **Sin modificación:** `POST`, `PUT`, `PATCH` y `DELETE` → `403`; el total siguió en 12.
- **Persistencia:** `docker compose down` **sin** `-v` conservó los dos volúmenes; tras `up` siguieron los **mismos 12 ids**,
  el login, el documento (SHA-256 idéntico), las notificaciones, la cola del outbox y el reporte.
- **Seis frentes acumulados:** registro y activación por correo; login, logout y restricciones de ADMIN; recuperación de
  contraseña; solicitudes de permisos y transiciones prohibidas; órdenes de compra y transiciones prohibidas; persistencia
  de documentos tras reiniciar. Todo correcto (`a4-docker-part1.log`, `a4-docker-part3.log`).
- **README reproducible:** se usaron las formas de comando de la sección 20 (`Api Patch`, `Api Post`, `curl.exe -F`,
  filtros con `userId`, `entityType`, `desde`, `hasta`).
- **Limpieza:** solo `sfa4` (contenedores, red, volúmenes e imagen) y la carpeta temporal. Los contenedores, volúmenes e
  imágenes del usuario quedaron intactos.

## 8. Cierre

- V1–V5 sin cambios (`git diff` vacío sobre `db/migration`; V6 es un archivo nuevo) y V6 funciona (Flyway y ITs).
- Sin credenciales versionadas (`.env` no está versionado; el escaneo de patrones sobre el diff solo encontró contraseñas y tokens ficticios de pruebas, ninguna credencial real).
- Persistencia del historial tras reiniciar Docker: confirmada.
- Sin commits, push, merge ni tags.

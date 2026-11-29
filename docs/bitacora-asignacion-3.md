# Bitácora de la Asignación 3 — Auditoría y corrección de la Práctica 5

Línea base auditada: tag `practica-5` (`30ce40c`). Rama de trabajo: `feature/asignacion-3-audit`.
Esta bitácora se entiende sin acceder a `.agent/` (carpeta ignorada por Git): las evidencias se citan aquí.

## Contexto y método

- **Auditoría:** Codex no pudo iniciarla (`CreateProcessWithLogonW: 1920`), así que la hizo Claude Code (modelo Claude Sonnet 5.5) por instrucción de la persona responsable del proyecto. Se leyeron `AGENTS.md`, `docs/criterios-notificaciones-reportes.md`, el README y el código, y se escribieron sondas de integración (PostgreSQL real con Testcontainers, `MockMvc`) para confirmar cada defecto. Las sondas se conservaron fuera del árbol de pruebas (`.agent/audit/AuditProbesIT.java.txt`) y no forman parte de la suite.
- **Corrección:** Claude Code, por instrucción explícita de esta sesión, un commit por hallazgo, con el procedimiento RED → corrección → GREEN → pruebas relacionadas → `git diff --check` → commit.
- **Requisitos no definidos:** RD-02, RD-03, RD-11 y RD-12 no están definidos en el repositorio; no se evaluaron ni se inventó su contenido (RD-12 se interpretó solo como «regresión ejecutable sin levantar la aplicación completa»). RD-07 (entrada inválida rechazada con control) y RD-08 (no exponer trazas) sí figuran en `docs/practica-1/requirements.md`.
- **Qué se descartó (para no inventar defectos):** un oráculo independiente en Java sobre 300 solicitudes y 300 órdenes aleatorias (límites, microsegundos, `DAY/WEEK/MONTH`, ADMIN/STANDARD) dio 0 discrepancias con los reportes; una matriz de entradas extremas de fechas y un fuzz de notificaciones, cola y preferencias no produjo ningún 5xx; 8 aprobaciones paralelas de una misma solicitud produjeron un único 204, un aviso y un correo.

| Hallazgo | Gravedad | Commit | Área |
|---|---|---|---|
| H01 | baja/media | `51a6336` | Notificaciones |
| H02 | media | `d8fa1df` | Notificaciones / validación de entrada |
| H03 | media | `545ab64` | Órdenes, notificaciones y reportes (integridad) |

---

## H01 — El motivo de rechazo se trunca en silencio en el aviso y el correo

- **Gravedad:** baja/media.
- **Requisito afectado:** RF-NOT-02 — «el rechazo incluye el motivo literal».
- **Qué se pidió en P5:** que al rechazar una solicitud con motivo no blanco el solicitante recibiera un aviso y un correo con el motivo literal (criterio RF-NOT-02 del documento de criterios). El criterio no fijaba una longitud máxima.
- **Qué entregó el agente:** el dominio solo comprobaba que el motivo no estuviera en blanco (`PermissionRequest.requireValidReason`). El notificador (`PublishingPermissionEventNotifier.requestRejected`) recortaba el texto al tamaño del aviso con `Notification.truncate`, con el comentario «el motivo se guarda literal en la solicitud; solo el texto del aviso se recorta si no cabe», y había una prueba que fijaba ese recorte (`anOversizedReasonIsTruncatedOnlyInTheNoticeSoItStaysValid`).
- **Reproducción:** `POST /api/v1/permission-requests/{id}/reject` con `{"reason":"xxxx…"}` de 3000 caracteres, como ADMIN. Sonda `longRejectionReasonIsKeptLiteralInNotificationAndEmail`.
  - Esperado: motivo completo en solicitud, aviso y correo, o un `400`.
  - Obtenido: `204`; `rejection_reason` con 3000 caracteres y `notifications.message` con 2000 terminado en «…»; el correo reutiliza ese texto. Salida de la sonda: `stored reason length=3000 notification message length=2000`.
- **Por qué pasó inadvertido:** las pruebas de P5 usaron motivos cortos; el criterio decía «literal» sin definir un máximo, y la propia prueba del recorte lo legitimaba como diseño. Nadie probó el límite exacto ni el límite más uno.
- **Instrucción de corrección entregada a Claude Code:** «Definir una longitud máxima del motivo en el dominio, considerando el espacio adicional de las plantillas de notificación. Rechazar motivos que excedan el máximo con HTTP 400. Todo motivo aceptado debe conservarse completo en la solicitud, notificación y correo. Probar el límite exacto y el límite más uno.» Commit pedido: `fix(H01): validate rejection reason length and preserve notification content`.
- **Corrección y responsable (Claude Code):** `PermissionRequest.MAX_REASON_LENGTH = 1500` (la plantilla añade unos 70 caracteres; 1500 deja holgura bajo los 2000 del aviso). `reject()` lanza `InvalidPermissionRequestException` (→ `400`) si se excede. El tope se aplica solo a decisiones nuevas: `restore()` no lo aplica, para que filas antiguas sigan cargando. El notificador ya no trunca (`message = base + reason`). `Notification.truncate` queda sin uso en producción; se conservó junto con su prueba.
- **Commit:** `51a6336`.
- **Prueba de regresión:** `src/test/java/com/stockflow/permission/domain/RejectionReasonRegressionTest` (casos `h01_*`) y `PublishingPermissionEventNotifierTest.h01_aReasonOfTheMaximumLengthIsCarriedWholeAndTheNoticeStaysValid` (sustituye a la prueba del recorte, que dejó de ser válida).
  - Comando: `.\mvnw.cmd -q test "-Dtest=RejectionReasonRegressionTest"`.
  - RED (antes de tocar producción; sin errores de compilación): `Tests run: 2, Failures: 1` — `h01_aReasonOneCharacterOverTheMaximumIsRefusedAndTheRequestStaysPending`: «Expecting actual not to be null» (no se lanzó excepción con 1501 caracteres). El caso de exactamente 1500 pasaba (es la guarda).
  - GREEN: los casos de la clase pasan (4/4 con H02 incluidos al final) y las pruebas relacionadas (`PermissionRequestTest`, `PermissionNotificationTriggersTest`, `NotificationTest`, `NotificationFlowIT` 26 pruebas, `PermissionHttpIT`, `PermissionManagementIT`) terminan sin fallos.
- **Prevención:** `AGENTS.md` y los criterios exigen longitud máxima validada en dominio para todo texto libre, conservación íntegra de lo aceptado (sin truncado silencioso), holgura para plantillas y pruebas de límite exacto y límite más uno.

---

## H02 — Un motivo con carácter NUL devuelve HTTP 500

- **Gravedad:** media.
- **Requisito afectado:** RD-07 (entrada inválida rechazada de forma controlada) y la regla de criterios «cuerpos inválidos → `400`»; ruta de RF-NOT-02.
- **Qué se pidió en P5:** rechazar con `400` los cuerpos inválidos, sin devolver SQL ni trazas (RD-08 sí se cumplía: el error era genérico).
- **Qué entregó el agente:** la validación del motivo (heredada de P3) solo comprobaba «no en blanco». P5 añadió el aviso de rechazo sobre esa misma entrada sin pruebas negativas con caracteres de control.
- **Reproducción:** `POST /api/v1/permission-requests/{id}/reject` con `{"reason":"mal\u0000motivo"}` como ADMIN. Sonda `rejectionWithNulCharacterDoesNotReturn5xx`.
  - Esperado: `400`. Obtenido: `500` (`PROBE reject NUL reason -> 500`; log: `Unhandled error of type DataIntegrityViolationException`). PostgreSQL no admite U+0000 en columnas `text`.
- **Por qué pasó inadvertido:** no existían casos de borde de texto libre (NUL, longitud, Unicode). El defecto venía de P3 y P5 no lo cubrió al añadir el aviso.
- **Instrucción de corrección entregada a Claude Code:** «Rechazar el carácter NUL antes de persistir. Devolver HTTP 400 en lugar de 500. No impedir arbitrariamente caracteres legítimos como tildes y saltos de línea. Revisar si la misma causa se repite en otras validaciones del motivo. Utilizar un motivo corto en la prueba para que H01 no enmascare H02.» Commit pedido: `fix(H02): reject invalid null characters in rejection reasons`.
- **Corrección y responsable (Claude Code):** `PermissionRequest.reject()` rechaza U+0000 con `InvalidPermissionRequestException` («rejectionReason contains invalid characters»). Se permiten tildes, `\r\n`, tabulaciones, comillas tipográficas y emoji. Revisión de causas repetidas: el motivo es el único texto libre de P5 que llega a una columna `text`; el resto de entradas son booleanos, UUID, enumerados o fechas ya validadas.
- **Commit:** `d8fa1df`.
- **Prueba de regresión:** `RejectionReasonRegressionTest` (casos `h02_*`, motivo corto `"mal\u0000motivo"`).
  - Comando: `.\mvnw.cmd -q test "-Dtest=RejectionReasonRegressionTest"`.
  - RED: `Tests run: 4, Failures: 1` — `h02_aShortReasonContainingNulIsRefusedAndTheRequestStaysPending`: «Expecting actual not to be null»; `h02_legitimateAccentsAndLineBreaksAreStillAccepted` pasaba. (Un primer intento falló por un error de compilación de la propia prueba, ya corregido antes de dar el RED por válido.)
  - GREEN: 4/4; `PermissionHttpIT`, `PermissionManagementIT` y `PermissionPersistenceIT` sin fallos. La sonda HTTP posterior dio `PROBE reject NUL reason -> 400`.
- **Prevención:** la lista estándar de pruebas de texto libre (vacío, solo espacios, NUL, máximo, Unicode legítimo) y la regla de validar caracteres incompatibles con la persistencia, en `AGENTS.md` y en los criterios.

---

## H03 — Un STANDARD ajeno puede enviar y cancelar órdenes de otro usuario (integridad)

- **Gravedad:** media.
- **Clasificación honesta:** defecto de integridad derivado de **criterios incompletos** al introducir propietarios y métricas en P5. **No** es una regresión del contrato original de P3 (ese contrato decía «STANDARD o ADMIN activo» y las pruebas de P3 lo fijaban) y **no** es una fuga de datos del reporte (los reportes mantienen su aislamiento de lectura; lo afectado es el dato de origen).
- **Requisitos/criterios afectados:** RF-NOT-03 (propietario = actor creador), RF-REP-02 y RF-REP-04 (métricas y alcance por propietario) y la regla de `AGENTS.md` de revalidar la propiedad de los recursos.
- **Qué se pidió en P5:** que cada orden nueva tuviera propietario (`owner_user_id`) y fechas `submitted_at`/`approved_at`, usados para avisar al propietario y para el alcance de los reportes. No se definió quién podía modificar una orden ajena.
- **Qué entregó el agente:** propietario y fechas correctos y reportes aislados en lectura; `SubmitPurchaseOrder` y `CancelPurchaseOrder` conservaron el contrato de P3 sin comparar el actor con el propietario.
- **Reproducción** (sonda `h03OwnershipAndPostApprovalProbes`, HTTP real sobre PostgreSQL): A crea dos borradores; B es otro STANDARD, no propietario.
  - B `POST /purchase-orders/{a1}/submit` → `204`; en la base `state=SUBMITTED`, `owner_is_A=true`, `submitted_at` fijado por B.
  - B `POST /purchase-orders/{a2}/cancel` → `204`; la orden de A queda `CANCELLED` (terminal).
  - A intenta cancelar su propia orden ya enviada → `403`.
  - Esperado: B recibe `403` y nada cambia. Obtenido: `204` y cambio de estado/fechas. Consecuencia: un tercero decide `submitted_at` del propietario (y con él su promedio/mínimo/máximo de eficiencia) o saca órdenes de sus métricas.
- **Por qué pasó inadvertido:** las pruebas de P5 verificaron lectura aislada, no escritura sobre recursos ajenos; las pruebas de P3 fijaban el comportamiento permisivo (por ejemplo `aStandardOrAdminSubmitsADraftWithSupplier` enviaba con un actor distinto del propietario). Los criterios definían el propietario sin definir la regla de escritura.
- **Instrucción de corrección entregada a Claude Code:** «STANDARD únicamente puede enviar y cancelar órdenes propias. ADMIN conserva sus facultades. Órdenes históricas sin propietario: solo ADMIN puede ejecutar esas operaciones. Preservar las restricciones preexistentes de permisos, roles y estados. Un actor no autorizado recibe HTTP 403 y no modifica estado ni fechas. Aplicar la autorización dentro de los casos de uso correspondientes. Actualizar docs/maquina-de-estados.md.» Commit pedido: `fix(H03): enforce purchase order ownership and protect report integrity`.
- **Corrección y responsable (Claude Code):** `PurchaseOrderActors.requireOwnerOrAdmin`, aplicada en `SubmitPurchaseOrder` y en `CancelPurchaseOrder` con la orden ya bloqueada y **antes** de la validación de estado (un tercero recibe `403` y no `409`, así no averigua el estado de una orden ajena). Un STANDARD sigue sin poder cancelar órdenes fuera de `DRAFT`. Documentado en `docs/maquina-de-estados.md` y en las filas de endpoints del README.
- **Commit:** `545ab64`.
- **Prueba de regresión:** `src/test/java/com/stockflow/inventory/application/PurchaseOrderOwnershipRegressionTest` (9 casos `h03_*`, casos de uso con repositorio en memoria, sin Spring ni PostgreSQL) y el IT HTTP `PurchaseOrderLifecycleHttpIT.h03_aStandardCannotSubmitOrCancelAnotherUsersOrderAndTheRowIsUntouched`.
  - Comando: `.\mvnw.cmd -q test "-Dtest=PurchaseOrderOwnershipRegressionTest"`.
  - RED: `Tests run: 9, Failures: 5` — fallan `h03_aStandardUserCannotSubmitAnotherUsersDraft`, `…CannotCancelAnotherUsersDraft`, `…CannotSubmitAnOwnerlessHistoricalDraft`, `…CannotCancelAnOwnerlessHistoricalDraft` y `h03_ownershipIsCheckedBeforeTheOrderState`; pasan los 4 de control (propietario, ADMIN y regla previa de cancelación).
  - GREEN: 9/9. Primera ejecución de las pruebas existentes: 4 fallos legítimos por la nueva regla (STANDARD actuando sobre orden de otro). Se actualizaron sus expectativas para que el STANDARD sea el propietario, sin eliminar ni debilitar cobertura de transiciones: `PurchaseOrderTransitionUseCasesTest` (4), `PurchaseOrderLifecycleHttpIT` (3) y `PurchaseOrderTransitionConcurrencyIT` (1). Después, pruebas relacionadas (`PurchaseOrder*Test`, `*WebTest`, `PurchaseOrderTransitionConcurrencyIT`, `PurchaseOrderLifecycleHttpIT`, `PurchaseOrderPersistenceIT`, `CreatePurchaseOrderAuthorizationIT`, `NotificationFlowIT`, `ReportsIT`) sin fallos.
- **Prevención:** en `AGENTS.md` y los criterios, toda entidad con propietario declara quién puede modificarla; la autorización de escritura vive en el caso de uso; se protege la integridad de las métricas y se exigen pruebas de operaciones sobre recursos ajenos o históricos.

---

## Observaciones que no se corrigieron (decisiones abiertas)

Reproducidas pero sin incumplir un criterio escrito; se registran como decisiones pendientes en los criterios:

- Un valor vacío de `desde`/`hasta`/`granularity` se trata como ausente (`200` con la ventana por defecto).
- Una orden aprobada y luego cancelada sigue contando en `approvedCount` (la métrica mide aprobaciones por `approved_at`).
- 15 solicitudes PENDING idénticas de un usuario generan 15 correos a cada ADMIN activo (sin deduplicación).
- `PATCH /notifications/preferences` acepta `0` y `"false"` por coerción de escalares.

## Verificación de la suite

Tras los tres commits, `.\mvnw.cmd clean verify -Pintegration-test` → `BUILD SUCCESS`: 416 pruebas unitarias y 258 de integración, sin fallos, errores ni omitidas. Es el único comando documentado en el README para ejecutar toda la suite.

## Validación acumulada en Docker (entorno aislado)

Copia temporal del código del commit `545ab64`, configuración solo desde `.env.example`, proyecto Compose propio, puerto 18080 e imagen etiquetada aparte (no se tocaron la imagen, los volúmenes ni los contenedores del usuario); al terminar se eliminaron únicamente los recursos de la prueba. Se reconstruyó la imagen y arrancaron `db`, `smtp`, `app` y `outbox-worker` (API `UP`). Todo fue por HTTP real salvo lo indicado:

- **Frente 1:** registro `201`, login sin activar `403`, activación con el token del correo enviado por el worker, `204`.
- **Frente 2:** `403` a STANDARD en `/admin/users` y `/admin/outbound-emails`, `401` anónimo, logout `204` y token posterior `401`.
- **Frente 3:** `forgot` `202`; clave débil `400`; reset `204`; token reutilizado `400`; clave antigua `401`, nueva `200`.
- **Frente 4:** aprobar `204`; rechazar o aprobar tras resolver `409`; motivo en blanco `400`; auto-aprobación `409`; inexistente `404`; STANDARD `403`.
- **Frente 5:** sin permiso `403`; aprobar un `DRAFT` `409`; ciclo `DRAFT→SUBMITTED→APPROVED→RECEIVED` `204`; repetir o cancelar una orden recibida `409`; STANDARD aprobando `403`.
- **Frente 6:** subida de un PNG, `docker compose down` sin `-v`, nuevo `up`: volúmenes conservados, login del usuario, descarga con SHA-256 idéntico, notificaciones, cola y reporte presentes.
- **H01:** motivo de 1501 caracteres `400`; de 1500 `204`; en PostgreSQL `char_length(notification.message)=1570` (plantilla de 70 + los 1500 completos) y correo `SENT`. El cuerpo del correo no se pudo inspeccionar en Mailpit porque este no persiste mensajes tras `down`; se apoya en el mismo texto del aviso.
- **H02:** motivo con NUL `400` (antes `500`); motivo con tilde y salto de línea `204`.
- **H03:** STANDARD ajeno `403` al enviar y al cancelar; propietario `204`; ADMIN envía orden ajena `204`.

Incidencias de la propia validación (no del producto): mis expectativas iniciales para el registro (`202`) y para el motivo de 1500 caracteres fallaron por mi script (el registro devuelve `201`; una `ñ` mal codificada por PowerShell duplicó la longitud); se corrigió el script y se repitió.

## Cambios preventivos (coinciden con `AGENTS.md` y `docs/criterios-notificaciones-reportes.md`)

1. Todo texto libre tiene longitud máxima validada en dominio (`400` al excederla).
2. Se rechazan los caracteres que la persistencia no puede guardar (U+0000); Unicode legítimo y saltos de línea siguen válidos.
3. Un motivo aceptado se conserva íntegro en solicitud, aviso y correo; el máximo deja holgura para las plantillas.
4. La autorización de escritura sobre órdenes se basa en la propiedad (STANDARD propias, ADMIN todas, históricas solo ADMIN), en el caso de uso y antes que el estado.
5. `submitted_at`/`approved_at` solo los fija un actor autorizado, para proteger las métricas.
6. Pruebas obligatorias: límite exacto y límite más uno, entradas inválidas (vacío, espacios, NUL) y operaciones sobre recursos ajenos, con una regresión identificada por hallazgo.

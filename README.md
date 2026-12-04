# StockFlow

StockFlow utiliza Spring Boot 4.1 y Java 21 para administrar inventario y compras. La Práctica 1 implementa el
control de acceso completo: registro con activación por correo, sesiones JWT con logout y bloqueo, recuperación y
cambio de contraseña, administración de usuarios por rol, cola de correo (outbox) con un worker SMTP separado, y la
máquina de estados de la Orden de Compra. La Asignación 2 añade la Gestión de Permisos (solicitar, aprobar o rechazar
`PURCHASE_ORDER_CREATE` y aplicarlo a la creación de órdenes): ver la
[sección 14](#14-gestión-de-permisos-asignación-2). La tabla de endpoints está en la sección 5.

El proyecto final añade la interfaz web en Angular (`frontend/`). Arranque completo con Docker:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose up --build -d
```

| Servicio | URL local |
|---|---|
| Interfaz web | http://localhost:4200 |
| API | http://localhost:8080/api/health |
| Mailpit (correos de desarrollo) | http://localhost:8025 |

Más detalle: [guía de demostración](docs/demo-proyecto-final.md) y [contratos usados por la interfaz](docs/frontend-api-contracts.md).

Documentos de la Práctica 1:

- [docs/practica-1/guia-verificacion.md](docs/practica-1/guia-verificacion.md): pasos para verificar cada criterio.
- [docs/practica-1/matriz-verificacion.md](docs/practica-1/matriz-verificacion.md): requisito → código → prueba.
- [docs/maquina-de-estados.md](docs/maquina-de-estados.md): estados y transiciones de la Orden de Compra.

## Requisitos

- **JDK 21 o superior.** Comprueba tu versión con `java -version`.
- **Git.**
- **PostgreSQL** (probado con la versión 16) y una base de datos vacía para la aplicación. La API, el worker y el
  bootstrap del primer ADMIN la necesitan.
- **Docker**, solo para las pruebas de integración (`verify -Pintegration-test`), que levantan su propio PostgreSQL
  con Testcontainers. No hace falta para ejecutar la aplicación ni las pruebas unitarias.
- **No hace falta instalar Maven.** El proyecto trae Maven Wrapper (`mvnw` y `mvnw.cmd`),
  que descarga Maven 3.9.16 y las dependencias la primera vez que se ejecuta. Para esa
  primera ejecución se necesita internet.

## 1. Clonar el repositorio

```bash
git clone https://github.com/josemiguelm12/stockflow.git
cd stockflow
```

## 2. Instalar las dependencias y ejecutar las pruebas

En Windows (PowerShell):

```powershell
.\mvnw.cmd test
```

En Linux, macOS o Git Bash:

```bash
./mvnw test
```

Debe terminar con `BUILD SUCCESS`.

## 3. Levantar la aplicación

Antes de arrancar, define las variables de entorno de la sección 5 en la misma terminal. Sin ellas, la aplicación
no arranca. Al iniciar, Flyway aplica las migraciones pendientes (V1 a V6).

En Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run
```

En Linux, macOS o Git Bash:

```bash
./mvnw spring-boot:run
```

La aplicación queda escuchando en `http://localhost:8080`. Para detenerla, pulsa `Ctrl + C`
en esa terminal.

## 4. Comprobar que responde

Abre `http://localhost:8080/api/health` en el navegador o, desde otra terminal:

```bash
curl http://localhost:8080/api/health
```

En Windows PowerShell escribe `curl.exe` en lugar de `curl`. La respuesta debe ser
parecida a esta (el orden de los campos puede variar):

```json
{"status":"UP","application":"StockFlow"}
```

## 5. PostgreSQL, variables de entorno y migraciones

La aplicación necesita PostgreSQL. Flyway aplica `src/main/resources/db/migration` al arrancar
(`V1__identity_foundation.sql` crea `users`, `auth_sessions`, `one_time_tokens` y
`outbound_emails`; `V2__purchase_order_state_machine.sql` crea `purchase_orders`;
`V3__permission_management.sql` crea `permission_requests` y `user_permissions`). Las migraciones solo avanzan; no
hay rollback automático. Para ver las aplicadas:
`SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;`.

Define estas variables en tu entorno (los nombres y su propósito están en `.env.example`;
nunca subas un `.env` con valores reales). Spring Boot no lee `.env` por sí solo:

| Variable | Propósito |
|---|---|
| `SPRING_DATASOURCE_URL` | URL JDBC, p. ej. `jdbc:postgresql://localhost:5432/stockflow` |
| `SPRING_DATASOURCE_USERNAME` | Usuario de PostgreSQL |
| `SPRING_DATASOURCE_PASSWORD` | Contraseña de PostgreSQL |
| `STOCKFLOW_CORS_ALLOWED_ORIGINS` | Orígenes permitidos, separados por comas (sin `*`), p. ej. `http://localhost:4200` |
| `STOCKFLOW_OUTBOX_ENCRYPTION_KEY` | Clave AES-256 del outbox: Base64 de exactamente 32 bytes |
| `STOCKFLOW_OUTBOX_ENCRYPTION_KEY_ID` | Identificador no vacío de esa clave (permite rotarla) |
| `STOCKFLOW_PUBLIC_ACTIVATION_URL` | URL pública de la landing de activación, p. ej. `http://localhost:8080/activate` |
| `STOCKFLOW_ACTIVATION_TOKEN_TTL` | Vigencia del token de activación, duración ISO-8601 (p. ej. `PT24H`) |
| `STOCKFLOW_SMTP_HOST`, `STOCKFLOW_SMTP_PORT`, `STOCKFLOW_SMTP_FROM` | Servidor SMTP y remitente; solo los usa el worker |
| `STOCKFLOW_SMTP_USERNAME`, `STOCKFLOW_SMTP_PASSWORD` | Credenciales SMTP (vacías si el servidor no exige autenticación) |
| `STOCKFLOW_WORKER_ENABLED` | `true` solo al ejecutar el worker de correo (sección 7); vacío o sin definir en la API normal (no es un secreto) |
| `STOCKFLOW_JWT_SECRET` | Secreto HMAC del JWT: Base64 de exactamente 32 bytes aleatorios (obligatorio, solo la API) |
| `STOCKFLOW_RATE_LIMIT_GLOBAL_PER_MINUTE` | Solicitudes por minuto y por IP a `/api/v1/**`; vacío = `120` (no es un secreto) |
| `STOCKFLOW_RATE_LIMIT_LOGIN_PER_MINUTE` | Solicitudes por minuto y por IP a `POST /api/v1/auth/login`; vacío = `10` |
| `STOCKFLOW_PUBLIC_PASSWORD_RESET_URL` | URL pública absoluta de la landing de recuperación, p. ej. `http://localhost:8080/reset-password` (obligatoria, no es un secreto) |
| `STOCKFLOW_PASSWORD_RESET_TOKEN_TTL` | Vigencia del token de recuperación, duración ISO-8601 positiva; vacío = `PT30M` |
| `STOCKFLOW_RATE_LIMIT_PASSWORD_FORGOT_PER_MINUTE` | Solicitudes por minuto y por IP a `POST /api/v1/auth/password/forgot`; vacío = `5` |
| `STOCKFLOW_RATE_LIMIT_PASSWORD_RESET_PER_MINUTE` | Ídem a `POST /api/v1/auth/password/reset`; vacío = `10` |
| `STOCKFLOW_RATE_LIMIT_PASSWORD_CHANGE_PER_MINUTE` | Ídem a `POST /api/v1/auth/password/change`; vacío = `5` |
| `STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED` | `true` solo para crear el primer ADMIN (sección 10); vacío o `false` en el uso normal |
| `STOCKFLOW_ADMIN_BOOTSTRAP_EMAIL` | Email del primer ADMIN; solo se lee con el bootstrap habilitado |
| `STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD` | Contraseña del primer ADMIN (política de contraseñas); solo con el bootstrap habilitado. Nunca la versione |

Sin las variables `SPRING_DATASOURCE_*`, `STOCKFLOW_CORS_ALLOWED_ORIGINS`, `STOCKFLOW_PUBLIC_ACTIVATION_URL`,
`STOCKFLOW_ACTIVATION_TOKEN_TTL`, `STOCKFLOW_PUBLIC_PASSWORD_RESET_URL`, `STOCKFLOW_JWT_SECRET` y las dos del outbox,
la aplicación no arranca (la URL de recuperación debe ser absoluta, `http` o `https`). Una clave del outbox o un
secreto JWT que no sea Base64 de 32 bytes también impide el arranque. El worker de correo no necesita
`STOCKFLOW_JWT_SECRET`. La API arranca sin SMTP; solo el worker lo exige.

Los comandos del worker y del bootstrap usan además `SPRING_MAIN_WEB_APPLICATION_TYPE=none`. Es una variable
estándar de Spring Boot que impide abrir el puerto HTTP en esos procesos. No es de StockFlow ni va en `.env.example`.

Para generar la clave del outbox y el secreto JWT (cada uno distinto):

```powershell
$b = New-Object byte[] 32; [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

```bash
openssl rand -base64 32
```

Seguridad HTTP: solo `GET /api/health`, `GET /activate`, `GET /reset-password`, los tres `POST /api/v1/auth/*` de la
sección 7, `POST /api/v1/auth/login` y `POST /api/v1/auth/password/{forgot,reset}` son públicos;
`GET /api/v1/auth/me`, `POST /api/v1/auth/logout` y `POST /api/v1/auth/password/change` exigen Bearer; las rutas
`/api/v1/admin/users…` de la sección 10 exigen Bearer de un usuario con rol `ADMIN`; en Gestión de Permisos
(sección 14), crear y listar solicitudes y crear órdenes exigen Bearer, y aprobar o rechazar exige rol `ADMIN`; en
Órdenes de Compra (sección 15), enviar y cancelar exigen rol `STANDARD` o `ADMIN` y aprobar o recibir rol `ADMIN`;
cualquier otra ruta se deniega (401 sin credenciales, 403 con ellas).

### Endpoints y acceso

Resumen de todas las rutas. El detalle de cada una está en las secciones 7 a 10 y, para Gestión de Permisos, en la
[sección 14](#14-gestión-de-permisos-asignación-2). Los errores responden con
`ProblemDetail` (JSON), sin trazas ni SQL.

| Método | Ruta | Acceso | Cuerpo mínimo | Resultado esperado |
|---|---|---|---|---|
| GET | `/api/health` | Público | — | `200 {"status":"UP","application":"StockFlow"}` |
| POST | `/api/v1/auth/register` | Público | `{"email","password"}` | `201`; email repetido `409`; datos inválidos `400` |
| POST | `/api/v1/auth/activate` | Público | `{"token"}` | `204`; token inválido, vencido o usado `400` |
| POST | `/api/v1/auth/resend-activation` | Público | `{"email"}` | Siempre `202` con el mismo cuerpo |
| GET | `/activate` | Público | — | `200` página HTML de activación |
| POST | `/api/v1/auth/login` | Público | `{"email","password"}` | `200 {"accessToken","tokenType","expiresIn"}`; credenciales incorrectas o cuenta bloqueada `401`; cuenta no activa o reset obligatorio `403` |
| GET | `/api/v1/auth/me` | Bearer | — | `200 {"id","email","role"}`; sin Bearer válido `401` |
| POST | `/api/v1/auth/logout` | Bearer | — | `204`; el token deja de servir |
| POST | `/api/v1/auth/password/forgot` | Público | `{"email"}` | Siempre `202` con el mismo cuerpo; email mal formado `400` |
| POST | `/api/v1/auth/password/reset` | Público | `{"token","newPassword"}` | `204`; token no utilizable o contraseña débil `400` |
| POST | `/api/v1/auth/password/change` | Bearer | `{"currentPassword","newPassword"}` | `204`; contraseña actual incorrecta o nueva débil `400` |
| GET | `/reset-password` | Público | — | `200` página HTML de recuperación |
| GET | `/api/v1/admin/users?page=0&size=20` | Bearer ADMIN | — | `200` página de usuarios; STANDARD `403` |
| PATCH | `/api/v1/admin/users/{id}/role` | Bearer ADMIN | `{"role"}` | `204`; conflicto `409`; inexistente `404` |
| PATCH | `/api/v1/admin/users/{id}/status` | Bearer ADMIN | `{"accountStatus"}` | `204`; conflicto `409`; inexistente `404` |
| POST | `/api/v1/admin/users/{id}/force-password-reset` | Bearer ADMIN | Sin cuerpo | `202`; cualquier cuerpo `400`; cuenta no activa `409` |
| GET | `/api/v1/admin/outbound-emails?state=&page=0&size=20` | Bearer ADMIN | — | `200` página de entregas del outbox (sección 7.1); `state` opcional `PENDING`/`SENT`/`FAILED`, otro valor `400`; STANDARD `403`; anónimo `401` |
| GET | `/api/v1/admin/audit-logs?userId=&entityType=&desde=&hasta=&page=0&size=20` | Bearer ADMIN | — | `200` página del historial de auditoría (sección 20); STANDARD `403`; anónimo `401`; filtros inválidos `400` |
| GET | `/api/v1/reports/permission-requests?desde=&hasta=&granularity=` | Bearer | — | `200` conteo de solicitudes por período y estado (sección 18); rango inválido `400`; anónimo `401` |
| GET | `/api/v1/reports/purchase-order-approval-efficiency?desde=&hasta=&granularity=` | Bearer | — | `200` eficiencia de aprobación de órdenes (sección 18); rango inválido `400`; anónimo `401` |
| POST | `/api/v1/permission-requests` | Bearer | `{"permissionCode":"PURCHASE_ORDER_CREATE"}` | `201 {"id","status":"PENDING"}`; código ausente o desconocido `400` |
| GET | `/api/v1/permission-requests?mine=&status=&page=0&size=20` | Bearer | — | `200` historial paginado: STANDARD solo las propias; ADMIN todas o, con `mine=true`, las suyas; filtro inválido `400` |
| GET | `/api/v1/purchase-orders?status=&page=0&size=20` | Bearer STANDARD o ADMIN | — | `200` página de órdenes: ADMIN todas, STANDARD solo las propias; filtro inválido `400` |
| GET | `/api/v1/purchase-orders/{id}` | Bearer STANDARD o ADMIN | — | `200` detalle; STANDARD sobre ajena o histórica sin propietario `403`; inexistente `404` |
| GET | `/api/v1/permission-requests/pending` | Bearer | — | `200` lista (`id`, `requestedBy`, `permissionCode`, `requestedAt`): todas para ADMIN, solo las propias para STANDARD |
| POST | `/api/v1/permission-requests/{id}/approve` | Bearer ADMIN | Sin cuerpo | `204` (queda `APPLIED` y se concede el permiso); STANDARD `403`; inexistente `404`; ya resuelta, propia o de un permiso ya concedido `409` |
| POST | `/api/v1/permission-requests/{id}/reject` | Bearer ADMIN | `{"reason"}` | `204`; motivo ausente o en blanco `400`; STANDARD `403`; inexistente `404`; ya resuelta o propia `409` |
| POST | `/api/v1/purchase-orders` | Bearer | `{"supplierId"}` opcional | `201 {"id"}` con el permiso `PURCHASE_ORDER_CREATE` concedido; sin él `403`, también para un ADMIN |
| POST | `/api/v1/purchase-orders/{id}/submit` | Bearer STANDARD o ADMIN | Sin cuerpo | `204` (`DRAFT -> SUBMITTED`); STANDARD sobre una orden ajena o histórica sin propietario `403`; sin proveedor o fuera de `DRAFT` `409`; inexistente `404` |
| POST | `/api/v1/purchase-orders/{id}/approve` | Bearer ADMIN | Sin cuerpo | `204` (`SUBMITTED -> APPROVED`); STANDARD `403`; inexistente `404`; otro estado `409` |
| POST | `/api/v1/purchase-orders/{id}/receive` | Bearer ADMIN | Sin cuerpo | `204` (`APPROVED -> RECEIVED`); STANDARD `403`; inexistente `404`; otro estado `409` |
| POST | `/api/v1/purchase-orders/{id}/cancel` | Bearer STANDARD o ADMIN | Sin cuerpo | `204` (`-> CANCELLED`); STANDARD fuera de `DRAFT` o sobre una orden ajena/histórica `403`; inexistente `404`; terminal `409` |

Cualquier ruta o método que no esté en la tabla responde `401` sin credenciales o `403` con ellas. Además, el rate
limiting de la sección 8 puede responder `429` en las rutas `/api/v1/**`.

## 6. Pruebas

Un solo comando ejecuta la suite completa: primero las pruebas unitarias y MVC (Surefire, `*Test`, incluido un
servidor SMTP de prueba en memoria) y después las de integración (Failsafe, `*IT`), que usan Testcontainers con
PostgreSQL real. No hace falta levantar la aplicación ni una base de datos propia, pero Docker debe estar en
ejecución.

En Linux, macOS o Git Bash:

```bash
./mvnw clean verify -Pintegration-test
```

En Windows (PowerShell):

```powershell
.\mvnw.cmd clean verify -Pintegration-test
```

Este es el **único comando** para ejecutar toda la suite (unitarias, MVC e integración, incluidas las regresiones H01–H03 de la Asignación 3; el resultado de la última ejecución figura al final de esta sección). Debe terminar con `BUILD SUCCESS`, sin fallos ni errores en ninguna de las dos fases. Si Docker no está en ejecución,
las pruebas de integración fallan al arrancar el contenedor; eso no indica un error del código. `./mvnw test` ejecuta
solo la primera fase (unitarias y MVC) y no basta para validar la Gestión de Permisos.

Última ejecución completa (proyecto final): 2026-12-03, `BUILD SUCCESS`: 504 pruebas unitarias y MVC más 277 de integración (781), sin fallos, errores ni omitidas; interfaz: 21 pruebas, lint, verificación de tipos y build correctos.

Interfaz web (Node 22.12 o superior de la serie 22, dentro de `frontend/`):

```powershell
npm ci
npm run typecheck
npm run lint
npm test
npm run build
```

Para desarrollar sin reconstruir la imagen: levante la API en el puerto 8080 y ejecute `npm start`; el proxy de
`proxy.conf.json` envía `/api` a la API y la interfaz queda en http://localhost:4200.

## 7. Registro, activación y correo

| Método | Ruta | Resultado |
|---|---|---|
| POST | `/api/v1/auth/register` | `{"email","password"}` → `201`; email repetido `409`; datos inválidos `400` |
| POST | `/api/v1/auth/activate` | `{"token"}` → `204`; token inválido, vencido o ya usado `400` |
| POST | `/api/v1/auth/resend-activation` | `{"email"}` → siempre `202` con el mismo cuerpo, exista o no la cuenta |
| GET | `/activate` | Página mínima que activa la cuenta al pulsar un botón |

La contraseña requiere al menos 8 caracteres, una letra y un número. El registro crea la cuenta
`PENDING_ACTIVATION` y deja un correo `PENDING` en el outbox, con el enlace cifrado (AES-256-GCM);
la API nunca habla con SMTP. El enlace del correo es `STOCKFLOW_PUBLIC_ACTIVATION_URL#token=...`: el token va en
el fragmento, que el navegador no envía al servidor.

Los correos los envía un **worker**, un proceso aparte que procesa los `PENDING`, los marca `SENT` y termina.
Con las variables `STOCKFLOW_SMTP_*` definidas (PowerShell):

```powershell
$env:STOCKFLOW_WORKER_ENABLED = "true"
$env:SPRING_MAIN_WEB_APPLICATION_TYPE = "none"
.\mvnw.cmd spring-boot:run
```

(en Bash: `STOCKFLOW_WORKER_ENABLED=true SPRING_MAIN_WEB_APPLICATION_TYPE=none ./mvnw spring-boot:run`).
Cada ejecución del worker procesa como máximo 50 envíos y termina. Si dos workers corren a la vez no se reclama el
mismo correo (`FOR UPDATE SKIP LOCKED`). No se garantiza "exactamente una vez": si el proceso cae justo después de
que SMTP acepta el mensaje y antes de marcar `SENT`, ese correo puede reenviarse.

Verificación manual con un SMTP real: registra un correo propio, ejecuta el worker, abre el enlace recibido y pulsa
**Activar cuenta**.

### 7.1 Reintentos, estado `FAILED` y consulta de la cola

Un correo tiene **tres intentos totales**: el inicial, un reintento a partir de 1 minuto después del primer fallo y
un último reintento a partir de 5 minutos después del segundo fallo. El worker solo reclama los `PENDING` cuyo
`next_attempt_at` ya venció, así que ejecutarlo antes no reenvía nada. Tras el tercer fallo el correo queda `FAILED`
(terminal): no vuelve a reclamarse ni a enviarse y se descarta su payload cifrado. Un `SENT` tampoco se reenvía.
Las operaciones que originan correos (registro, recuperación, notificaciones funcionales) solo escriben en el
outbox, por lo que funcionan con SMTP caído; la entrega ocurre únicamente en el worker.

Cada fila registra `state`, `attempt_count`, `last_attempt_at`, `next_attempt_at`, `sent_at`, `failed_at` y
`last_error`. `last_error` está sanitizado: solo el tipo de fallo (por ejemplo `SMTP delivery failed (MailConnectException)`),
nunca el mensaje de la excepción, el destinatario, el enlace ni credenciales.

**Consulta administrativa** (`GET /api/v1/admin/outbound-emails`, solo ADMIN): devuelve
`{items, page, size, totalElements, totalPages}`, los más recientes primero, con `id`, `recipient`, `templateKey`,
`state`, `attemptCount`, `enqueuedAt`, `lastAttemptAt`, `nextAttemptAt`, `sentAt`, `failedAt` y `lastError`. Filtros:
`state` (`PENDING`, `SENT`, `FAILED`), `page` (≥ 0) y `size` (1 a 100, por defecto 20). Nunca incluye el payload,
tokens ni credenciales SMTP.

**Cómo provocar un fallo SMTP y ver los reintentos** (PowerShell, solo entorno local):

1. Registra un usuario con `POST /api/v1/auth/register` (la API responde `201` aunque SMTP no exista).
2. Ejecuta el worker con un servidor inexistente: `$env:STOCKFLOW_SMTP_HOST = "127.0.0.1"`,
   `$env:STOCKFLOW_SMTP_PORT = "1"`, `$env:STOCKFLOW_SMTP_FROM = "noreply@stockflow.local"` y, además,
   `STOCKFLOW_WORKER_ENABLED=true` y `SPRING_MAIN_WEB_APPLICATION_TYPE=none` como arriba.
3. Consulta `GET /api/v1/admin/outbound-emails?state=PENDING` con un Bearer de ADMIN: verás `attemptCount: 1`,
   `nextAttemptAt` a +1 minuto y `lastError` sanitizado.
4. Vuelve a ejecutar el worker pasado 1 minuto (`attemptCount: 2`, `nextAttemptAt` a +5 minutos) y de nuevo pasados
   5 minutos más: el correo pasa a `FAILED` (`attemptCount: 3`, `failedAt` informado). Con `?state=FAILED` aparece ahí
   y ninguna ejecución posterior lo reenvía.
5. Para ver la recuperación, apunta `STOCKFLOW_SMTP_HOST`/`PORT` a un SMTP válido (por ejemplo Mailpit, sección 16)
   antes de que se agoten los intentos: el siguiente intento elegible lo deja `SENT`.

Las pruebas automáticas (`OutboxRetryIT`) verifican esos plazos con un reloj controlable, sin esperas reales.

## 8. Sesiones, bloqueo y rate limiting

| Método | Ruta | Resultado |
|---|---|---|
| POST | `/api/v1/auth/login` | `{"email","password"}` → `200 {"accessToken","tokenType":"Bearer","expiresIn":900}` |
| GET | `/api/v1/auth/me` | Con `Authorization: Bearer <token>` → `{"id","email","role"}` |
| POST | `/api/v1/auth/logout` | Con Bearer → `204`; el mismo token deja de servir de inmediato |

- **Rechazos:** un email con formato inválido devuelve `400` (no depende de si la cuenta existe). Usuario
  desconocido, contraseña incorrecta y cuenta bloqueada devuelven el mismo `401` genérico.
  Credenciales correctas de una cuenta que no está `ACTIVE` devuelven `403` (cuenta no activa) y no crean sesión.
  Credenciales correctas de una cuenta con reset de contraseña forzado por un ADMIN devuelven `403`
  (`Password reset required`), tampoco crean sesión, y hay que completar el reset (sección 9).
- **JWT:** HS256, 15 minutos fijos, claims `sub` (usuario), `jti`, `iat` y `exp`; sin email, rol ni datos sensibles.
  El `jti` se guarda en `auth_sessions` (nunca el JWT). En cada petición se validan firma, expiración, sesión
  vigente y no revocada, y que el usuario siga `ACTIVE`; email y rol se leen de la base de datos, así que un cambio
  de rol o una desactivación se reflejan de inmediato. El token solo se acepta en la cabecera `Authorization`
  (no en query string ni cookies).
- **Bloqueo por cuenta:** el quinto fallo consecutivo bloquea la cuenta 15 minutos; durante el bloqueo se rechaza
  incluso la contraseña correcta, sin crear sesión ni incrementar el contador. Al vencer, se evalúan de nuevo las
  credenciales: un fallo mantiene el contador y abre otro bloqueo; un acierto lo limpia. Los intentos de una misma
  cuenta se serializan con un bloqueo de fila, así que solicitudes simultáneas no eluden el umbral.
- **Rate limiting** (independiente del bloqueo): por IP de la conexión, ventana fija de un minuto; `/api/v1/**`
  120 por minuto y `POST /api/v1/auth/login` 10 por minuto adicionales (las rutas de contraseña de la sección 9 tienen
  los suyos, independientes entre sí). Al superarlo responde `429` con
  `Retry-After`. `X-Forwarded-For` se ignora a propósito (es falsificable). `/api/health` y `/activate` quedan fuera.
  **Limitación:** el estado vive en memoria de un solo proceso; con varias instancias o detrás de un
  proxy que oculte la IP real haría falta un almacén distribuido o configurar la IP del cliente, fuera de alcance.
  El estado está acotado a 50 000 IPs: si se llena (p. ej. una inundación de IPs distintas), se descartan las
  ventanas vencidas y, si no basta, las IPs *nuevas* reciben `429` hasta que venza la ventana; los límites de las IPs
  ya registradas nunca se reinician.

## 9. Recuperación y cambio de contraseña

| Método | Ruta | Resultado |
|---|---|---|
| POST | `/api/v1/auth/password/forgot` | `{"email"}` → siempre `202` con el mismo cuerpo `{"message":"If the account is eligible, a password reset email will be sent."}`; email mal formado `400` |
| POST | `/api/v1/auth/password/reset` | `{"token","newPassword"}` → `204`; token inválido, vencido, usado o de otro propósito `400` genérico; contraseña que no cumple la política `400` |
| POST | `/api/v1/auth/password/change` | Con Bearer, `{"currentPassword","newPassword"}` → `204`; contraseña actual incorrecta `400` genérico; sin Bearer `401` |
| GET | `/reset-password` | Página mínima con el formulario de nueva contraseña (no cambia estado por GET) |

- **Solicitud (`forgot`):** devuelve exactamente la misma respuesta exista o no la cuenta y esté `ACTIVE`,
  `PENDING_ACTIVATION` o `DISABLED`. Solo una cuenta `ACTIVE` recibe un token y un correo; para el resto no se muta nada.
  Una nueva solicitud invalida el token anterior, así que nunca hay más de un token vigente por usuario.
- **Token:** 32 bytes aleatorios (`SecureRandom`), de un solo uso, vigente 30 minutos por defecto
  (`STOCKFLOW_PASSWORD_RESET_TOKEN_TTL`; deja de valer en el instante exacto de vencimiento). En la base de datos solo
  existe su hash SHA-256; el correo lo lleva cifrado (AES-256-GCM) en el outbox. El enlace es
  `STOCKFLOW_PUBLIC_PASSWORD_RESET_URL#token=...`: el token va en el fragmento, nunca en path ni query.
- **Correo:** igual que la activación (sección 7): la API solo deja el correo `PENDING` en el outbox y el worker lo envía;
  si SMTP está apagado, la respuesta no cambia y el correo sigue pendiente. El worker entrega la plantilla de
  recuperación sin alterar la de activación.
- **Landing:** lee el token del fragmento, lo borra de la barra de direcciones antes de cualquier petición y solo hace
  `POST /api/v1/auth/password/reset` cuando el usuario envía el formulario. Un GET (prefetch, escáner de enlaces)
  nunca consume el token. Se sirve con `Cache-Control: no-store` y una CSP estricta.
- **Contraseña nueva:** política de siempre (mínimo 8 caracteres, una letra y un número, máximo 72 bytes). Si no la
  cumple, el token no se consume ni cambia nada.
- **Tras un reset o un cambio exitoso:** se actualiza el hash BCrypt, se limpia `password_reset_required`, se invalidan los
  demás tokens de recuperación y se **revocan todas las sesiones del usuario** (incluida la que autorizó `change`);
  no se crea sesión ni se devuelve JWT: hay que iniciar sesión de nuevo. `change` solo actúa sobre el usuario del
  Bearer (no acepta un `userId`) y no modifica el contador de fallos ni el bloqueo de login.
- **Concurrencia:** `forgot`, `reset` y `change` bloquean primero la fila del usuario y después tokens, sesiones y outbox
  (mismo orden que la activación): dos redenciones del mismo token permiten como máximo un éxito.
- **Rate limiting:** `forgot` 5, `reset` 10 y `change` 5 por minuto y por IP (configurables), además del límite global.

## 10. Administración de usuarios y primer ADMIN

Todas estas rutas exigen `Authorization: Bearer` de un usuario con rol `ADMIN`: sin token o con un token inválido
responden `401`; con un usuario `STANDARD`, `403`. El rol se lee de la base de datos en cada petición, así que un
cambio de rol se aplica en la siguiente petición sin emitir otro JWT.

| Método | Ruta | Cuerpo | Resultado |
|---|---|---|---|
| GET | `/api/v1/admin/users?page=0&size=20` | — | `200` con `items` (`id`, `email`, `role`, `accountStatus`, `passwordResetRequired`, `createdAt`, `updatedAt`), `page`, `size`, `totalElements`, `totalPages` |
| PATCH | `/api/v1/admin/users/{id}/role` | `{"role":"ADMIN"}` o `"STANDARD"` | `204` |
| PATCH | `/api/v1/admin/users/{id}/status` | `{"accountStatus":"ACTIVE"}` o `"DISABLED"` | `204` |
| POST | `/api/v1/admin/users/{id}/force-password-reset` | — | `202` (sin token ni enlace en la respuesta) |

- **Listado:** orden estable `createdAt`, luego `id`. `page >= 0` y `size` entre 1 y 100; otro valor da `400`. Nunca
  incluye hash, intentos fallidos, bloqueo, tokens ni sesiones.
- **Errores:** UUID mal formado `400`; usuario inexistente `404`; cambio no permitido `409` genérico. Los cuerpos son
  cerrados: cualquier propiedad distinta de la indicada (p. ej. `userId`, `email`) da `400`.
- **Rol:** solo `ADMIN` o `STANDARD`; asignar el mismo rol no hace nada (`204`). Un ADMIN no puede cambiar su propio
  rol, y no se puede degradar al último ADMIN activo (`409`).
- **Estado:** solo `ACTIVE` o `DISABLED`. Desactivar exige una cuenta `ACTIVE` y revoca todas sus sesiones de inmediato;
  reactivar exige una cuenta `DISABLED` que alguna vez se activó y no revive sesiones ni limpia el bloqueo de login.
  Un ADMIN no puede desactivarse a sí mismo ni desactivar al último ADMIN activo (`409`). Pedir el estado actual no
  hace nada (`204`).
- **Reset forzado:** solo sobre una cuenta `ACTIVE` (pendiente o deshabilitada: `409`). Marca el reset como
  obligatorio, invalida los tokens de recuperación anteriores, encola un correo de recuperación (el mismo flujo de la
  sección 9) y revoca todas las sesiones del usuario, también la del ADMIN si se lo aplica a sí mismo. La contraseña
  anterior deja de abrir sesión de inmediato; al completar el reset con el enlace, todo vuelve a la normalidad.
  Repetirlo invalida el token anterior. La operación no llama a SMTP: si el servidor de correo está caído, el correo
  queda pendiente para el worker.
- **Concurrencia:** los cambios de rol y estado (y el bootstrap) se serializan con un bloqueo transaccional de
  PostgreSQL, así que dos operaciones simultáneas nunca dejan el sistema sin ADMIN activos.
- **Registro:** cada operación deja un evento `admin_event` en el log con IDs, acción y resultado (sin emails,
  contraseñas ni tokens). Además, estas operaciones quedan en el historial persistente de auditoría
  (sección 20).

### Crear el primer ADMIN (bootstrap)

El primer ADMIN se crea con un **proceso aparte** (no hay endpoint HTTP para ello). Solo necesita las variables
`SPRING_DATASOURCE_*` y las tres de bootstrap: no arranca el servidor web, no envía correo y no pide el secreto JWT,
CORS, URLs públicas, SMTP ni la clave del outbox. En PowerShell:

```powershell
$env:STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED = "true"
$env:STOCKFLOW_ADMIN_BOOTSTRAP_EMAIL = "<email del primer ADMIN>"
$env:STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD = "<contraseña segura>"
$env:SPRING_MAIN_WEB_APPLICATION_TYPE = "none"
.\mvnw.cmd spring-boot:run
```

(en Bash: `STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED=true STOCKFLOW_ADMIN_BOOTSTRAP_EMAIL=... STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD=... SPRING_MAIN_WEB_APPLICATION_TYPE=none ./mvnw spring-boot:run`).

El proceso termina e informa en el log `Admin bootstrap finished: created`, `promoted` o `already-present`, sin
mostrar el email ni la contraseña:

- **`created`:** no había ningún ADMIN y el email no existía. Se crea un usuario `ACTIVE` con rol `ADMIN`.
- **`promoted`:** no había ningún ADMIN y el email es de un usuario `ACTIVE` con rol `STANDARD`. Pasa a `ADMIN`, su
  contraseña se reemplaza por la de bootstrap y se revocan sus sesiones y tokens de recuperación.
- **`already-present`:** ese email ya es ADMIN. No cambia nada, ni siquiera la contraseña; repetir es seguro.

Falla sin modificar datos si el email o la contraseña no son válidos, si el email es de una cuenta pendiente o
deshabilitada, o si ya existe otro ADMIN con un email distinto (los siguientes ADMIN se crean promoviendo usuarios
con la API). Cuando termine, **vuelva a dejar `STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED` vacío o en `false`** y quite la
contraseña del entorno: con el bootstrap deshabilitado la aplicación arranca normalmente y no toca ningún usuario.

## 11. Máquina de estados de la Orden de Compra

Los estados y transiciones de `PurchaseOrder` (migración `V2__purchase_order_state_machine.sql`) están documentados
en [docs/maquina-de-estados.md](docs/maquina-de-estados.md). `POST /api/v1/purchase-orders` (sección 14) crea una
orden en `DRAFT` solo si el usuario tiene concedido `PURCHASE_ORDER_CREATE`; las transiciones (enviar, aprobar,
recibir y cancelar) se describen en la [sección 15](#15-gestión-de-órdenes-de-compra-práctica-3).

## 12. Verificación de la Práctica 1

- [docs/practica-1/guia-verificacion.md](docs/practica-1/guia-verificacion.md): guía paso a paso, desde un checkout
  limpio, con el resultado o código HTTP esperado en cada paso (correo real, token doble o vencido, cinco fallos,
  logout, requests manuales de ADMIN, reset, SMTP apagado, doble worker, reinicio y máquina de estados).
- [docs/practica-1/matriz-verificacion.md](docs/practica-1/matriz-verificacion.md): matriz de cada requisito (RF-CA,
  RF-NOT, RF-NEG, RD, Git) con la clase que lo implementa, la prueba automática que lo cubre y cómo reproducirlo.

## 13. Entrega

Cada funcionalidad se desarrolló en su propia rama y se fusionó en `main` mediante un pull request:

| PR | Rama | Contenido |
|---|---|---|
| #6 | `chore/p1-foundation` | PostgreSQL, Flyway (V1), seguridad base, CORS |
| #7 | `feature/p1-registration-activation` | Registro, activación, reenvío, outbox y worker SMTP |
| #8 | `feature/p1-session-auth` | Login, `/me`, logout, bloqueo y rate limiting |
| #9 | `feature/p1-password-recovery` | Recuperación y cambio de contraseña |
| #10 | `feature/p1-user-administration` | Administración de usuarios y bootstrap del primer ADMIN |
| #11 | `feature/p1-business-states` | Máquina de estados de la Orden de Compra (V2) |

Esta documentación final llega en la rama `docs/p1-readme-qa`.

La versión evaluada se marca con el tag **`practica-1`** sobre `main`. Se crea **solo después** de que el PR de
documentación esté aprobado y fusionado, y con `main` actualizado:

```bash
git checkout main
git pull origin main
git tag practica-1
git push origin practica-1
```

En Moodle se entregan la URL del repositorio y el nombre del tag, `practica-1`. El tag anterior, `asignacion-1`,
pertenece a otra entrega y no se mueve ni se borra.

## 14. Gestión de Permisos (Asignación 2)

Un usuario solicita el permiso de negocio `PURCHASE_ORDER_CREATE`; un ADMIN distinto lo aprueba o lo rechaza con un
motivo. Al aprobar, en la misma transacción la solicitud pasa a `APPLIED` y se concede el permiso; si algo falla, no
cambia nada. Crear una orden de compra exige ese permiso concedido: los roles `ADMIN`/`STANDARD` no lo sustituyen.

| Método | Ruta | Acceso | Cuerpo | Resultado |
|---|---|---|---|---|
| POST | `/api/v1/permission-requests` | Bearer | `{"permissionCode":"PURCHASE_ORDER_CREATE"}` | `201 {"id","status":"PENDING"}` |
| GET | `/api/v1/permission-requests/pending` | Bearer | — | `200` con `id`, `requestedBy`, `permissionCode`, `requestedAt`; ADMIN ve todas, STANDARD solo las suyas |
| POST | `/api/v1/permission-requests/{id}/approve` | Bearer ADMIN | Sin cuerpo | `204` |
| POST | `/api/v1/permission-requests/{id}/reject` | Bearer ADMIN | `{"reason":"<texto>"}` | `204` |
| POST | `/api/v1/purchase-orders` | Bearer | `{"supplierId":"<uuid>"}` opcional | `201 {"id"}` |

- **Identidad:** el solicitante, el decisor y su rol salen siempre de la sesión del Bearer, y el rol y el estado se
  vuelven a leer de la base de datos en cada operación. Cualquier `userId`, `requestedBy`, `role`, `status` o fecha
  enviados en el cuerpo o en la query se ignoran.
- **Errores** (`application/problem+json`, sin motivos, estados internos ni SQL): `400` JSON, UUID o código
  inválidos y motivo ausente o en blanco; `401` sin Bearer válido; `403` STANDARD en aprobar/rechazar, actor que ya no
  es ADMIN activo u orden sin permiso concedido; `404` solicitud inexistente; `409` solicitud ya resuelta o resolución
  de una solicitud propia.
- **Concurrencia:** las decisiones sobre una misma solicitud se serializan con un bloqueo de fila; dos aprobaciones
  simultáneas conceden el permiso una sola vez.
- **Permiso ya concedido:** un usuario que ya lo tiene puede volver a solicitarlo, pero aprobar esa segunda solicitud
  responde `409`: sigue `PENDING`, sin concesión, aviso, correo ni registro de auditoría nuevos. Puede rechazarse.
- **Límites conocidos:** `/pending` no está paginado; el historial `GET /api/v1/permission-requests` sí.

### Demostración reproducible (RF-GP-01 a RF-GP-07)

**Requisitos:** los de la sección «Requisitos» (JDK 21, Git, PostgreSQL 16; Docker solo para las pruebas de
integración), las variables de la sección 5 y la aplicación levantada (sección 3), que aplica V1–V6 al arrancar.
Comprueba `GET /api/health` como en la sección 4. No subas credenciales al repositorio: los valores entre `<...>` son
tuyos y solo existen en tu terminal.

**Usuarios.**

1. Crea el primer ADMIN con el bootstrap de la sección 10 usando `<admin-email>` y `<admin-password>`. Al terminar,
   deja `STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED` vacío o en `false` y elimina la contraseña del entorno
   (`Remove-Item Env:STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD` en PowerShell o `unset STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD` en
   Bash).
2. Registra y activa un usuario STANDARD (`<standard-email>`, `<standard-password>`) con el flujo de la sección 7:
   `POST /api/v1/auth/register`, ejecuta el worker y abre el enlace de activación del correo.

**Sesiones.** Cada Bearer dura 15 minutos; si una petición responde `401`, repite el login.

Bash (Linux, macOS o Git Bash):

```bash
API=http://localhost:8080/api/v1
login() { curl -s -X POST "$API/auth/login" -H 'Content-Type: application/json' \
  -d "{\"email\":\"$1\",\"password\":\"$2\"}" | sed -E 's/.*"accessToken":"([^"]+)".*/\1/'; }
ADMIN_TOKEN=$(login '<admin-email>' '<admin-password>')
STANDARD_TOKEN=$(login '<standard-email>' '<standard-password>')
curl -s "$API/auth/me" -H "Authorization: Bearer $ADMIN_TOKEN"      # anota el id del ADMIN
curl -s "$API/auth/me" -H "Authorization: Bearer $STANDARD_TOKEN"   # anota el id del STANDARD
```

PowerShell (los cuerpos JSON se pasan a `curl.exe` por la entrada estándar con `--data-binary '@-'`, para que
PowerShell no altere las comillas):

```powershell
$api = "http://localhost:8080/api/v1"
$env:ADMIN_TOKEN = (Invoke-RestMethod -Method Post "$api/auth/login" -ContentType "application/json" `
  -Body '{"email":"<admin-email>","password":"<admin-password>"}').accessToken
$env:STANDARD_TOKEN = (Invoke-RestMethod -Method Post "$api/auth/login" -ContentType "application/json" `
  -Body '{"email":"<standard-email>","password":"<standard-password>"}').accessToken
curl.exe -s "$api/auth/me" -H "Authorization: Bearer $env:ADMIN_TOKEN"
curl.exe -s "$api/auth/me" -H "Authorization: Bearer $env:STANDARD_TOKEN"
```

En cada paso va primero el bloque Bash y después el de PowerShell. `-i` imprime el código HTTP en la primera línea.

**RF-GP-01 — el STANDARD solicita el permiso.** Respuesta `201 {"id":"...","status":"PENDING"}`; se guarda el `id`.

```bash
REQUEST_ID=$(curl -s -X POST "$API/permission-requests" -H "Authorization: Bearer $STANDARD_TOKEN" \
  -H 'Content-Type: application/json' -d '{"permissionCode":"PURCHASE_ORDER_CREATE"}' \
  | sed -E 's/.*"id":"([^"]+)".*/\1/'); echo "$REQUEST_ID"
```

```powershell
$env:REQUEST_ID = (Invoke-RestMethod -Method Post "$api/permission-requests" -ContentType "application/json" `
  -Headers @{ Authorization = "Bearer $env:STANDARD_TOKEN" } -Body '{"permissionCode":"PURCHASE_ORDER_CREATE"}').id
$env:REQUEST_ID
```

**Preparación de RF-GP-07 — el ADMIN también solicita el permiso para sí mismo.** Repite el comando anterior con
`$ADMIN_TOKEN` (o `$env:ADMIN_TOKEN`) y guarda el `id` como `ADMIN_REQUEST_ID`.

**RF-GP-02 — consultar pendientes.** El ADMIN ve las dos solicitudes. El STANDARD, en la misma ruta, solo ve la suya:
no aparece `ADMIN_REQUEST_ID` aunque añada `?userId=...`.

```bash
curl -s "$API/permission-requests/pending" -H "Authorization: Bearer $ADMIN_TOKEN"
curl -s "$API/permission-requests/pending" -H "Authorization: Bearer $STANDARD_TOKEN"
```

```powershell
curl.exe -s "$api/permission-requests/pending" -H "Authorization: Bearer $env:ADMIN_TOKEN"
curl.exe -s "$api/permission-requests/pending" -H "Authorization: Bearer $env:STANDARD_TOKEN"
```

**RF-GP-05 (antes) — sin permiso no hay orden.** El STANDARD recibe `403`, y el ADMIN también, porque ningún rol
sustituye al permiso.

```bash
curl -s -i -X POST "$API/purchase-orders" -H "Authorization: Bearer $STANDARD_TOKEN"
curl -s -i -X POST "$API/purchase-orders" -H "Authorization: Bearer $ADMIN_TOKEN"
```

```powershell
curl.exe -s -i -X POST "$api/purchase-orders" -H "Authorization: Bearer $env:STANDARD_TOKEN"
curl.exe -s -i -X POST "$api/purchase-orders" -H "Authorization: Bearer $env:ADMIN_TOKEN"
```

**RF-GP-03 — el ADMIN aprueba y el permiso se aplica.** El STANDARD no puede aprobar (`403`); el ADMIN recibe `204`.

```bash
curl -s -i -X POST "$API/permission-requests/$REQUEST_ID/approve" -H "Authorization: Bearer $STANDARD_TOKEN"
curl -s -i -X POST "$API/permission-requests/$REQUEST_ID/approve" -H "Authorization: Bearer $ADMIN_TOKEN"
```

```powershell
curl.exe -s -i -X POST "$api/permission-requests/$env:REQUEST_ID/approve" -H "Authorization: Bearer $env:STANDARD_TOKEN"
curl.exe -s -i -X POST "$api/permission-requests/$env:REQUEST_ID/approve" -H "Authorization: Bearer $env:ADMIN_TOKEN"
```

Compruébalo con SQL de solo lectura (por ejemplo, en `psql`). Debe verse `status = APPLIED`; `decided_by` y
`applied_by` iguales al id del ADMIN; `decided_at` y `applied_at` con la fecha de la aprobación; y exactamente una
concesión cuyo origen es la solicitud.

```sql
SELECT status, requested_by, decided_by, decided_at, applied_by, applied_at, rejection_reason
FROM permission_requests WHERE id = '<REQUEST_ID>';
SELECT user_id, permission_code, source_request_id, granted_at
FROM user_permissions WHERE source_request_id = '<REQUEST_ID>';
```

**RF-GP-05 (después) — con el permiso aplicado, la orden se crea.** Respuesta `201 {"id":"..."}`. La orden queda en
`DRAFT`; se comprueba con `SELECT id, state FROM purchase_orders WHERE id = '<id>';`.

```bash
curl -s -i -X POST "$API/purchase-orders" -H "Authorization: Bearer $STANDARD_TOKEN"
```

```powershell
curl.exe -s -i -X POST "$api/purchase-orders" -H "Authorization: Bearer $env:STANDARD_TOKEN"
```

**RF-GP-06 — una solicitud resuelta no se vuelve a resolver.** Aprobar o rechazar de nuevo `REQUEST_ID` responde
`409`. Repite las dos consultas SQL anteriores: la fila no cambió y sigue habiendo una sola concesión.

```bash
curl -s -i -X POST "$API/permission-requests/$REQUEST_ID/approve" -H "Authorization: Bearer $ADMIN_TOKEN"
```

```powershell
curl.exe -s -i -X POST "$api/permission-requests/$env:REQUEST_ID/approve" -H "Authorization: Bearer $env:ADMIN_TOKEN"
```

**RF-GP-04 — rechazar exige un motivo.** El STANDARD crea una segunda solicitud con el mismo comando de RF-GP-01;
guarda su `id` como `SECOND_ID`. Si el ADMIN la rechaza sin motivo o con un motivo en blanco, recibe `400` y la
solicitud sigue `PENDING`. Con motivo recibe `204`, y el SQL muestra `status = REJECTED`, `decided_by`, `decided_at`
y `rejection_reason` tal como se escribió.

```bash
curl -s -i -X POST "$API/permission-requests/$SECOND_ID/reject" -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' -d '{"reason":"   "}'
curl -s -i -X POST "$API/permission-requests/$SECOND_ID/reject" -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' -d '{"reason":"No business justification"}'
```

```powershell
'{"reason":"   "}' | curl.exe -s -i -X POST "$api/permission-requests/$env:SECOND_ID/reject" `
  -H "Authorization: Bearer $env:ADMIN_TOKEN" -H "Content-Type: application/json" --data-binary '@-'
'{"reason":"No business justification"}' | curl.exe -s -i -X POST "$api/permission-requests/$env:SECOND_ID/reject" `
  -H "Authorization: Bearer $env:ADMIN_TOKEN" -H "Content-Type: application/json" --data-binary '@-'
```

**RF-GP-07 — nadie resuelve su propia solicitud.** Si el ADMIN intenta aprobar o rechazar `ADMIN_REQUEST_ID`, ambas
peticiones responden `409` y la fila sigue `PENDING`, sin concesión. Otro ADMIN sí podría resolverla (por ejemplo, un
usuario promovido con `PATCH /api/v1/admin/users/{id}/role`).

```bash
curl -s -i -X POST "$API/permission-requests/$ADMIN_REQUEST_ID/approve" -H "Authorization: Bearer $ADMIN_TOKEN"
curl -s -i -X POST "$API/permission-requests/$ADMIN_REQUEST_ID/reject" -H "Authorization: Bearer $ADMIN_TOKEN" \
  -H 'Content-Type: application/json' -d '{"reason":"Self review"}'
```

```powershell
curl.exe -s -i -X POST "$api/permission-requests/$env:ADMIN_REQUEST_ID/approve" -H "Authorization: Bearer $env:ADMIN_TOKEN"
'{"reason":"Self review"}' | curl.exe -s -i -X POST "$api/permission-requests/$env:ADMIN_REQUEST_ID/reject" `
  -H "Authorization: Bearer $env:ADMIN_TOKEN" -H "Content-Type: application/json" --data-binary '@-'
```

Todas las comprobaciones usan IDs capturados y SQL de solo lectura: ningún criterio exige modificar tablas a mano.

### Pruebas automáticas de la Asignación 2

Se ejecutan con el comando único de la [sección 6](#6-pruebas) (requiere Docker):

```bash
./mvnw clean verify -Pintegration-test
```

```powershell
.\mvnw.cmd clean verify -Pintegration-test
```

Debe terminar con `BUILD SUCCESS`. Las pruebas de la asignación son:

- **Unitarias y MVC:** `PermissionRequestTest`, `PermissionRequestTransitionPolicyTest`, `PermissionApplicationTest`,
  `CreatePurchaseOrderTest`, `PermissionRequestWebTest` y `PurchaseOrderWebTest`.
- **Integración:** `PermissionPersistenceIT`, `PermissionManagementIT`, `PermissionResolutionConcurrencyIT` y
  `PermissionHttpIT`.

## 15. Gestión de Órdenes de Compra (Práctica 3)

Cinco funcionalidades separables del módulo `inventory`, todas sobre la misma máquina de estados
(`PurchaseOrderTransitionPolicy`, ver [docs/maquina-de-estados.md](docs/maquina-de-estados.md)):

| Funcionalidad | Ruta | Acceso | Efecto |
|---|---|---|---|
| `CreatePurchaseOrder` | `POST /api/v1/purchase-orders` | STANDARD o ADMIN activo **y** `PURCHASE_ORDER_CREATE` concedido | `201 {"id"}`, orden en `DRAFT`; `supplierId` opcional |
| `SubmitPurchaseOrder` | `POST /api/v1/purchase-orders/{id}/submit` | ADMIN activo, o STANDARD propietario de la orden | `204`, `DRAFT -> SUBMITTED`; exige `supplierId` |
| `ApprovePurchaseOrder` | `POST /api/v1/purchase-orders/{id}/approve` | ADMIN activo | `204`, `SUBMITTED -> APPROVED` |
| `ReceivePurchaseOrder` | `POST /api/v1/purchase-orders/{id}/receive` | ADMIN activo | `204`, `APPROVED -> RECEIVED` |
| `CancelPurchaseOrder` | `POST /api/v1/purchase-orders/{id}/cancel` | ADMIN activo; STANDARD solo borradores propios | `204`, `DRAFT/SUBMITTED/APPROVED -> CANCELLED` |

- **Identidad:** el actor sale siempre del Bearer y su rol y estado se releen de la base en cada operación. Las rutas
  de transición no leen cuerpo: ningún `userId`, rol o estado enviado por el cliente influye.
- **Creación:** `CreatePurchaseOrder` comprueba en la capa de aplicación, con datos del servidor y antes de guardar
  nada: (1) que el usuario existe, (2) que su cuenta está `ACTIVE`, (3) que su rol es `ADMIN` o `STANDARD` y (4) que
  tiene concedido `PURCHASE_ORDER_CREATE`. El rol no sustituye al permiso: un ADMIN sin la concesión recibe `403`.
  Estas comprobaciones también se aplican cuando el caso de uso se invoca directamente, sin HTTP, así que no dependen
  solo de `SecurityConfig`: un usuario deshabilitado, pendiente de activación o inexistente no crea órdenes aunque
  conserve la concesión.
- **Errores** (`application/problem+json`, sin estados internos ni SQL): `400` UUID o cuerpo inválido; `401` sin
  Bearer válido; `403` rol o permiso insuficiente; `404` orden inexistente; `409` transición prohibida, estado
  terminal o envío sin proveedor. Un rechazo deja la orden exactamente como estaba.
- **Concurrencia:** cada transición es transaccional y carga la orden con `SELECT ... FOR UPDATE`; dos transiciones
  simultáneas sobre la misma orden se serializan y la segunda se evalúa contra el estado ya cambiado.
- **Persistencia:** se reutiliza la tabla `purchase_orders` (V2); no hay migración nueva y una transición solo
  actualiza `state`.

### Pruebas automáticas de la Práctica 3

La suite completa (Control de acceso, Gestión de Permisos y Órdenes de Compra) se ejecuta con el comando único de la
[sección 6](#6-pruebas) (requiere Docker):

```powershell
.\mvnw.cmd clean verify -Pintegration-test
```

Debe terminar con `BUILD SUCCESS`. Las pruebas del módulo de negocio son:

- **Unitarias y MVC:** `PurchaseOrderTransitionPolicyTest`, `PurchaseOrderTest`, `CreatePurchaseOrderTest`,
  `PurchaseOrderTransitionUseCasesTest`, `PurchaseOrderWebTest` y `PurchaseOrderTransitionWebTest`.
- **Integración:** `PurchaseOrderPersistenceIT`, `PurchaseOrderLifecycleHttpIT`,
  `PurchaseOrderTransitionConcurrencyIT`, `CreatePurchaseOrderAuthorizationIT` (invocación directa de la creación con
  la cuenta deshabilitada o pendiente de activación) y
  `PermissionHttpIT.anOrderIsForbiddenUntilTheApprovalAppliesTheGrant` (integración con Gestión de Permisos).

## 16. Contenedor (Práctica 4)

Para ejecutar StockFlow localmente solo se requieren Docker y Docker Compose. No instales Java, Maven ni PostgreSQL en el host.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose up --build -d
```

Son cinco servicios: `db`, `smtp`, `app`, `outbox-worker` y `frontend` (Nginx con la aplicación Angular, que reenvía
`/api` a `app` en el mismo origen y devuelve `index.html` en las rutas de la interfaz). La interfaz queda en
http://localhost:4200, la API en http://localhost:8080 (salud: `/api/health`) y la bandeja de Mailpit en
http://localhost:8025, publicada solo en `127.0.0.1`. PostgreSQL permanece en la red privada de Compose. Los enlaces de
activación y recuperación de los correos abren la interfaz (`STOCKFLOW_FRONTEND_URL`, por defecto
`http://localhost:4200`; si cambia `STOCKFLOW_FRONTEND_PORT`, cambie ambas). Detrás del proxy todos los navegadores
comparten IP, por lo que Compose amplía el límite global (`STOCKFLOW_PROXY_RATE_LIMIT_GLOBAL_PER_MINUTE`, 600). Para detener los servicios use `docker compose down`. Ese comando conserva los volúmenes nombrados `postgres-data` y `documents-data`; por tanto, al hacer posteriormente `docker compose up` se mantienen usuarios, sesiones, órdenes, permisos, documentos, binarios y borradores. `docker compose down -v` elimina esos volúmenes y destruye los datos locales.

Para comprobar persistencia, registre/active un usuario, cargue un documento, ejecute `docker compose down`, luego `docker compose up` y vuelva a consultar el usuario y el documento. No use `-v` para esa comprobación.

El servicio `smtp` usa Mailpit `axllent/mailpit:v1.33.1` solo internamente (SMTP `1025`, API `8025`). El worker se ejecuta periódicamente sin servidor HTTP. Para ver correo sin publicar puertos adicionales:

```bash
docker compose exec smtp /mailpit readyz
docker compose exec smtp wget -qO- http://localhost:8025/api/v1/messages
```

Tome el `ID` de un mensaje de la primera salida y consulte su contenido con `docker compose exec smtp wget -qO- http://localhost:8025/api/v1/message/<ID>`. No existe un endpoint público para revelar tokens.

## 17. API externa Mindee V2 (Práctica 4)

> **Estado verificado (proyecto final):** la petición real a Mindee respondió `402 Subscription inactive` al encolar un
> documento sintético, por lo que no se pudo completar una extracción real. Requiere reactivar la suscripción de la
> cuenta. StockFlow devuelve `503` controlado y deja el borrador en `FAILED`.

StockFlow usa Mindee V2 para convertir una factura PDF/JPEG/PNG en un borrador financiero revisable. `POST /api/v1/documents/{id}/extract-financial-data` crea o actualiza el borrador del documento; `GET /api/v1/documents/{id}/financial-extraction-draft` lo consulta. La extracción no modifica órdenes de compra ni importes de inventario.

Configure `STOCKFLOW_MINDEE_API_KEY`, `STOCKFLOW_MINDEE_MODEL_ID`, `STOCKFLOW_MINDEE_BASE_URL` y `STOCKFLOW_MINDEE_TIMEOUT`. El modelo debe ser un modelo financiero compatible de Mindee V2. Sin clave o modelo la API general sigue funcionando y la extracción devuelve un error controlado. También son controlados cuota, rate limit, errores del proveedor, resultados malformados y timeout. El proveedor se consulta mediante enqueue, job polling e inference final; los datos almacenados son proveedor, número, fecha, moneda de `locale.currency` e importe cuando estén presentes.

Ejemplo **ilustrativo, no una respuesta real** del recurso StockFlow:

```json
{"processingStatus":"EXTRACTED","reviewStatus":"PENDING_REVIEW","supplierName":"Example Supplier","invoiceNumber":"INV-42","invoiceDate":"2026-01-10","currency":"USD","totalAmount":12.50}
```

## Defectos

Defectos de la Práctica 2 (Variante B) sobre la Gestión de Permisos y la prueba existente que detecta cada uno. En la
versión sana todas estas pruebas pasan; con el defecto plantado, la prueba indicada falla. Se ejecutan con el comando
único de la [sección 6](#6-pruebas).

| Defecto | RF | Prueba que lo detecta | Qué comprueba |
|---|---|---|---|
| B1 — el rechazo acepta un motivo vacío (`""`) | RF-GP-04 | `PermissionApplicationTest.aRejectionWithoutAWrittenReasonChangesNothing` | Con motivo `null`, `""`, `" "` y `"\t\n "`, el rechazo lanza `InvalidPermissionRequestException` y la solicitud queda intacta (`PENDING`, sin `decidedBy`, `decidedAt` ni motivo) y sin guardarse. |
| B2 — se permite `APPROVED -> REJECTED` | RF-GP-06 | `PermissionRequestTest.rejectingAnApprovedRequestIsRejectedAndKeepsTheApproval`; `PermissionRequestTransitionPolicyTest.anApprovedRequestCannotBeRejected` | Rechazar una solicitud `APPROVED` lanza `InvalidPermissionRequestTransitionException` y conserva el estado y los datos de la aprobación; la política declara el par `APPROVED -> REJECTED` como no permitido. |
| B3 — un STANDARD puede aprobar | RF-GP-03 | `PermissionApplicationTest.standardDisabledOrUnknownActorsCannotResolve` | Un actor `STANDARD` (y uno deshabilitado o desconocido) que intenta aprobar o rechazar recibe `PermissionActorNotAuthorizedException`; la solicitud no cambia y no se concede el permiso. |
| B4 — se invierte la regla de auto-resolución | RF-GP-07 | `PermissionApplicationTest.anAdminCannotApproveOrRejectItsOwnRequest`; `PermissionApplicationTest.anotherAdminCanResolveAnAdminsRequest` | Un ADMIN que aprueba o rechaza su propia solicitud recibe `PermissionSelfResolutionException` y nada cambia; otro ADMIN sí la aprueba y queda `APPLIED` con la concesión para el solicitante. |
| B5 — se permite `APPLIED -> REJECTED` | RF-GP-06 | `PermissionApplicationTest.anAppliedRequestCannotBeRejectedAfterwards`; `PermissionRequestTest.anAppliedRequestCannotBeApprovedRejectedOrAppliedAgain` | Rechazar una solicitud `APPLIED` lanza `InvalidPermissionRequestTransitionException`; la solicitud sigue `APPLIED` con su decisión y aplicación, y la concesión se mantiene. |
| B6 — la aprobación no guarda `decidedBy` ni `decidedAt` | RF-GP-03 | `PermissionApplicationTest.anAdminApprovalAppliesThePermissionAndRecordsActorAndInstant` | Tras una aprobación válida, la solicitud guardada tiene `decidedBy` igual al ADMIN y `decidedAt` igual al instante de la aprobación, además de `APPLIED` y la concesión. |

Detectores adicionales en integración (PostgreSQL real), según la auditoría de la suite:
`PermissionManagementIT.aRejectionWithoutAWrittenReasonLeavesTheRowUntouched` y
`PermissionHttpIT.aRejectionNeedsAWrittenReasonAndKeepsItLiteral` (B1);
`PermissionManagementIT.aSecondApprovalOrALateRejectionChangesNoRowAndAddsNoGrant` (B5);
`PermissionManagementIT.resolutionAndGlobalListingFollowThePersistedRoleAndStatus` y
`PermissionHttpIT.unknownMalformedAndUnauthorizedResolutionsAreControlled` (B3);
`PermissionHttpIT.anAdminCannotResolveItsOwnRequestButAnotherAdminCan` (B4);
`PermissionManagementIT.approvalPersistsAppliedRequestAndExactlyOneGrantThatUnlocksPurchaseOrders` (B6).

### Defectos de la Práctica 3 (detectores preparados)

Mutaciones previstas sobre el módulo de Órdenes de Compra y la prueba existente que debe detectar cada una. **Ninguna
está plantada**: en la versión sana todas estas pruebas pasan.

| Defecto | Mutación | Prueba que lo detecta | Qué comprueba |
|---|---|---|---|
| P3-1 | La política permite `SUBMITTED -> RECEIVED` | `PurchaseOrderTransitionPolicyTest.submittedCannotSkipApprovalToReceived`; `PurchaseOrderTransitionPolicyTest.everyOtherPairIsRejectedByDefault` (tabla escrita a mano); `PurchaseOrderTransitionUseCasesTest.aSubmittedOrderCannotBeReceivedWithoutApproval` | El par `SUBMITTED -> RECEIVED` no está permitido y recibir una orden `SUBMITTED` lanza `InvalidPurchaseOrderTransitionException` sin cambiar ni guardar la orden. |
| P3-2 | La política permite `RECEIVED -> DRAFT` | `PurchaseOrderTransitionPolicyTest.receivedIsTerminalAndCannotReturnToDraft`; `PurchaseOrderTransitionPolicyTest.terminalStatesHaveNoExits`; `PurchaseOrderTransitionPolicyTest.onlyReceivedAndCancelledAreTerminal` | `RECEIVED` es terminal: no tiene destinos y `RECEIVED -> DRAFT` se rechaza. |
| P3-3 | Enviar no exige `supplierId` | `PurchaseOrderTest.aDraftWithoutSupplierCannotBeSubmittedAndStaysDraft`; `PurchaseOrderTransitionUseCasesTest.submittingADraftWithoutSupplierIsRejectedAndKeepsDraft`; `PurchaseOrderLifecycleHttpIT.submittingWithoutSupplierIs409AndTheRowStaysDraft` | Una orden sin proveedor no pasa de `DRAFT` a `SUBMITTED`: se lanza `PurchaseOrderSupplierRequiredException` (HTTP `409`) y la orden sigue en `DRAFT`. |
| P3-4 | Crear una orden no consulta Gestión de Permisos | `PermissionHttpIT.anOrderIsForbiddenUntilTheApprovalAppliesTheGrant` | Sin la concesión `PURCHASE_ORDER_CREATE`, STANDARD y ADMIN reciben `403` y no se crea ninguna orden; tras la aprobación de un ADMIN, el STANDARD crea la orden y queda persistida en `DRAFT`. |

## 18. Reportes (Práctica 5)

Dos reportes **agregados** (nunca listados): la agregación (`GROUP BY`, `COUNT`, `AVG`, `MIN`, `MAX`) la ejecuta
PostgreSQL y la respuesta no contiene ids de solicitudes, órdenes ni usuarios. Requieren Bearer (`401` sin sesión).

| Reporte | Pregunta que responde | Endpoint |
|---|---|---|
| Solicitudes de permisos | ¿Cuántas solicitudes hay en cada estado (`PENDING`, `APPROVED`, `APPLIED`, `REJECTED`) en cada período? Filtra por `requested_at`. | `GET /api/v1/reports/permission-requests` |
| Eficiencia de aprobación | ¿Cuánto tardan las órdenes de compra en pasar de `SUBMITTED` a `APPROVED`? Agrupa por `approved_at`. | `GET /api/v1/reports/purchase-order-approval-efficiency` |

**Parámetros (ambos reportes, todos opcionales):**

- `desde` y `hasta`: UTC, intervalo `[desde, hasta)` (`desde` inclusivo, `hasta` exclusivo). Formato: fecha `2026-03-01`
  (medianoche UTC) o instante con zona `2026-03-01T10:00:00Z`. Si se omiten ambos: últimos 30 días hasta ahora. Con uno
  solo, el otro se deriva (`hasta` = ahora, o `desde` = `hasta` − 30 días). Máximo 366 días; `desde = hasta` es un
  intervalo vacío válido. Formato incorrecto, `desde` posterior a `hasta` o más de 366 días responden `400`.
- `granularity`: tamaño del período, `DAY` (por defecto), `WEEK` (semana ISO, empieza el lunes) o `MONTH`, siempre en UTC.
  Otro valor responde `400`.

**Alcance:** un ADMIN obtiene agregados globales (`"scope":"GLOBAL"`). Un STANDARD obtiene solo lo suyo
(`"scope":"OWN"`): sus solicitudes (`requested_by`) o las órdenes de las que es propietario (`owner_user_id`). El actor
sale siempre de la sesión: parámetros como `userId` se ignoran. Las órdenes históricas sin propietario no se atribuyen
a ningún STANDARD (solo aparecen en el alcance global).

**Respuesta de solicitudes:** `{from, to, granularity, scope, groups:[{periodStart, status, count}]}`. Los grupos sin
filas se omiten; sin datos, `groups` es `[]` (`200`).

**Respuesta de eficiencia:** `{from, to, granularity, scope, unit:"SECONDS", groups:[{periodStart, approvedCount,
averageSeconds, minSeconds, maxSeconds}]}`. **Unidad: segundos** (`approved_at − submitted_at`); `approvedCount` es la
cantidad de órdenes aprobadas en el período. Solo cuentan las órdenes con `submitted_at` y `approved_at`: las
históricas anteriores a la Práctica 5 (sin fechas) quedan excluidas y no se inventan datos.

Ejemplos (PowerShell, con `$token` de un login; ver sección 8):

```powershell
$h = @{ Authorization = "Bearer $token" }
# Solicitudes por estado y día, marzo de 2026
Invoke-RestMethod -Headers $h "http://localhost:8080/api/v1/reports/permission-requests?desde=2026-03-01&hasta=2026-04-01"
# Eficiencia de aprobación por semana
Invoke-RestMethod -Headers $h "http://localhost:8080/api/v1/reports/purchase-order-approval-efficiency?desde=2026-03-01&hasta=2026-04-01&granularity=WEEK"
# Últimos 30 días (sin parámetros)
Invoke-RestMethod -Headers $h "http://localhost:8080/api/v1/reports/purchase-order-approval-efficiency"
```

Ejemplo de respuesta de eficiencia: `{"granularity":"DAY","scope":"GLOBAL","unit":"SECONDS","groups":[{"periodStart":"2026-03-01T00:00:00Z","approvedCount":3,"averageSeconds":3200.0,"minSeconds":600.0,"maxSeconds":7200.0}]}`.

**Cómo reproducir los resultados:** crea órdenes con `POST /api/v1/purchase-orders`, envíalas
(`/submit`) y apruébalas como ADMIN (`/approve`); la API fija `submitted_at` y `approved_at` y la duración sale de esa
diferencia. Las pruebas automáticas (`ReportsIT`, `ReportRangeTest`) insertan datos con fechas conocidas en
PostgreSQL (Testcontainers) y comprueban cada conteo, media, mínimo y máximo, los límites exactos del intervalo, el
aislamiento entre usuarios STANDARD, el alcance global de ADMIN, las órdenes históricas, los rangos inválidos y los
resultados vacíos.

## 19. Guía de entrega de la Práctica 5 (paso a paso)

Recorrido reproducible, de un clon limpio a notificaciones, cola de correo y reportes. Todos los comandos son de
Windows PowerShell, se ejecutan en la raíz del repositorio y usan solo rutas, servicios y scripts que existen. Los
valores entre `<...>` son suyos; los del `.env.example` son públicos y solo para desarrollo local.

### 19.1 Iniciar el proyecto desde un clon limpio

Solo se requieren Docker y Docker Compose (no Java, Maven ni PostgreSQL en el host):

```powershell
git clone https://github.com/josemiguelm12/stockflow.git
cd stockflow
if (-not (Test-Path .env)) { Copy-Item .env.example .env }   # el .env queda fuera de Git; no lo suba
docker compose up --build -d
docker compose ps                  # deben figurar db, smtp, app, outbox-worker y frontend
Invoke-RestMethod http://localhost:8080/api/health   # {"status":"UP","application":"StockFlow"}
```

Los servicios son `db` (PostgreSQL 16), `smtp` (Mailpit), `app` (API, sin worker), `frontend` (interfaz web) y
`outbox-worker` (proceso independiente que envía el correo cada `STOCKFLOW_WORKER_INTERVAL_SECONDS`, 15 por defecto).
Si el puerto 8080 está ocupado, cambie `STOCKFLOW_APP_PORT` en `.env` y use ese puerto en los ejemplos.

### 19.2 Primer ADMIN, usuarios y tokens

El primer ADMIN se crea con el proceso de bootstrap de la [sección 10](#crear-el-primer-admin-bootstrap), que en Docker
se ejecuta como un contenedor de un solo uso (no abre servidor web):

```powershell
docker compose run --rm -e STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED=true -e SPRING_MAIN_WEB_APPLICATION_TYPE=none `
  -e STOCKFLOW_ADMIN_BOOTSTRAP_EMAIL=<admin-email> -e STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD=<admin-password> app
```

El log termina con `Admin bootstrap finished: created`. Funciones de apoyo (pegue este bloque una vez por sesión de
PowerShell; ajuste `$api` si cambió el puerto):

```powershell
$api = "http://localhost:8080/api/v1"
function Api($method, $path, $token, $body) {
  $h = @{}
  if ($token) { $h.Authorization = "Bearer $token" }
  if ($body) { Invoke-RestMethod -Method $method "$api$path" -Headers $h -ContentType "application/json" -Body $body }
  else { Invoke-RestMethod -Method $method "$api$path" -Headers $h }
}
function Status($method, $path, $token, $body) {   # código HTTP; sirve para comprobar rechazos esperados
  try { Api $method $path $token $body | Out-Null; return 200 } catch { return [int]$_.Exception.Response.StatusCode }
}
function Login($email, $password) {
  (Api Post "/auth/login" $null (@{ email = $email; password = $password } | ConvertTo-Json)).accessToken
}
function MailToken($to) {                           # token del último correo de Mailpit para ese destinatario
  $list = (docker compose exec -T smtp wget -qO- http://localhost:8025/api/v1/messages) -join "`n" | ConvertFrom-Json
  $msg = $list.messages | Where-Object { $_.To[0].Address -eq $to } | Select-Object -First 1
  $mail = (docker compose exec -T smtp wget -qO- "http://localhost:8025/api/v1/message/$($msg.ID)") -join "`n" | ConvertFrom-Json
  [regex]::Match($mail.Text, 'token=(\S+)').Groups[1].Value
}
```

Registre y active un usuario STANDARD. El correo de activación lo envía el worker (espere unos 15–20 s):

```powershell
Api Post "/auth/register" $null '{"email":"<standard-email>","password":"<standard-password>"}'
Start-Sleep 20
Api Post "/auth/activate" $null (@{ token = (MailToken "<standard-email>") } | ConvertTo-Json)   # 204
$admin = Login "<admin-email>" "<admin-password>"
$std   = Login "<standard-email>" "<standard-password>"
```

Cada token dura 15 minutos (vuelva a hacer `Login` si una petición responde `401`) y el login está limitado a
10 intentos por minuto. `Api Post "/auth/logout" $std` cierra la sesión (`204`). Un STANDARD recibe `403` en
`/api/v1/admin/**` (por ejemplo `Status Get "/admin/users" $std` → `403`). La recuperación de contraseña
(`/auth/password/forgot` y `/auth/password/reset`, [sección 9](#9-recuperación-y-cambio-de-contraseña)) usa el mismo
`MailToken`.

### 19.3 Provocar los tres eventos de notificación

| Evento | Quién lo provoca | Quién recibe la notificación |
|---|---|---|
| Solicitud de permiso creada | STANDARD: `POST /permission-requests` | Todos los ADMIN activos |
| Solicitud de permiso aprobada o rechazada | ADMIN: `POST /permission-requests/{id}/approve` o `/reject` (con `reason`) | El solicitante (aunque su cuenta no esté activa) |
| Orden de compra aprobada | ADMIN: `POST /purchase-orders/{id}/approve` | El propietario de la orden (quien la creó) |

```powershell
# 1) Solicitud creada: el STANDARD pide el permiso; los ADMIN reciben un aviso.
$req = (Api Post "/permission-requests" $std '{"permissionCode":"PURCHASE_ORDER_CREATE"}').id

# 2) Solicitud resuelta: un ADMIN la aprueba (204) y el STANDARD recibe el aviso.
#    Para el rechazo use otra solicitud:  Api Post "/permission-requests/$id/reject" $admin '{"reason":"<motivo>"}'
Api Post "/permission-requests/$req/approve" $admin

# 3) Orden aprobada: con el permiso concedido el STANDARD crea y envía la orden y un ADMIN la aprueba.
$order = (Api Post "/purchase-orders" $std ('{"supplierId":"' + [guid]::NewGuid() + '"}')).id
Api Post "/purchase-orders/$order/submit" $std
Api Post "/purchase-orders/$order/approve" $admin
```

Cada evento crea la notificación interna y, salvo que el destinatario lo haya desactivado, un correo funcional en la
cola; ambos se escriben en la misma transacción del evento. Una orden histórica sin propietario no genera aviso.

### 19.4 Consultar, marcar como leídas y desactivar el correo funcional

Solo se ven las notificaciones propias (el usuario sale siempre de la sesión):

```powershell
$page = Api Get "/notifications?read=false&page=0&size=20" $std     # items, page, size, totalElements, totalPages
$page.items | Select-Object id, type, title, read
Api Post "/notifications/$($page.items[0].id)/read" $std            # 200; repetirlo conserva el readAt original
Api Get "/notifications/preferences" $std                           # {"functionalEmailEnabled":true}
Api Patch "/notifications/preferences" $std '{"functionalEmailEnabled":false}'
```

Con el correo funcional desactivado se siguen creando las notificaciones internas, pero no se encolan correos
funcionales. La preferencia no afecta a la activación ni a la recuperación de contraseña, que siempre se envían.
Una notificación ajena responde `404`.

### 19.5 Worker independiente

`app` arranca con `STOCKFLOW_WORKER_ENABLED=false`: la API nunca habla con SMTP, solo escribe en el outbox cifrado.
El worker es el servicio `outbox-worker` (sin servidor HTTP; cada ejecución procesa como máximo 50 correos y termina).
Para ver que es independiente, deténgalo, provoque un evento y compruebe que el correo queda pendiente:

```powershell
docker compose stop outbox-worker
# ... provoque un evento (19.3) y consulte la cola (19.7): state PENDING, attemptCount 0
docker compose run --rm --entrypoint java outbox-worker -jar /opt/stockflow/app.jar   # una ejecución manual
docker compose start outbox-worker                                                    # o reanude el bucle normal
docker compose logs --tail 20 outbox-worker                                           # "Outbox worker finished: sent=..., failed=..."
```

Los correos entregados se ven en Mailpit (`docker compose exec smtp wget -qO- http://localhost:8025/api/v1/messages`).

### 19.6 Provocar un fallo SMTP y ver los reintentos

Un correo tiene **tres intentos totales**: el inicial, un reintento a partir de 1 minuto después del primer fallo y un
último a partir de 5 minutos después del segundo. Tras el tercer fallo queda en `FAILED` (terminal, no se reenvía).

```powershell
docker compose stop smtp                       # con el worker en marcha; si lo arranca después, Compose reinicia smtp
# ... provoque un evento (19.3): la API responde con normalidad (no depende de SMTP)
Api Get "/admin/outbound-emails?state=PENDING" $admin   # attemptCount 1, nextAttemptAt = +1 min, lastError sanitizado
# Espere ~1 min: attemptCount 2, nextAttemptAt = +5 min. Espere ~5 min más: state FAILED, attemptCount 3, failedAt.
Api Get "/admin/outbound-emails?state=FAILED" $admin
docker compose start smtp                      # restablece SMTP; un FAILED no se reenvía, un PENDING sí al vencer su plazo
```

Los plazos son mínimos: el worker comprueba cada 15 s, así que el intento real ocurre en la siguiente pasada. Las
pruebas automáticas (`OutboxRetryIT`) verifican los plazos exactos con un reloj controlable.

### 19.7 Consultar la cola como ADMIN

```powershell
Api Get "/admin/outbound-emails?page=0&size=20" $admin            # todos, los más recientes primero
Api Get "/admin/outbound-emails?state=FAILED" $admin              # PENDING, SENT o FAILED
(Api Get "/admin/outbound-emails" $admin).items | Select-Object templateKey, state, attemptCount, nextAttemptAt, lastError
Status Get "/admin/outbound-emails" $std                          # 403 para STANDARD; 401 sin token
```

Cada fila muestra `state`, `attemptCount`, `enqueuedAt`, `lastAttemptAt`, `nextAttemptAt`, `sentAt`, `failedAt` y
`lastError` (solo el tipo de fallo). Nunca incluye el payload, tokens ni credenciales.

### 19.8 Reportes con dos rangos de fechas

Detalle de parámetros y respuestas en la [sección 18](#18-reportes-práctica-5). Con los datos del recorrido anterior:

```powershell
$hoy = (Get-Date).ToUniversalTime()
$d = { param($n) $hoy.AddDays($n).ToString("yyyy-MM-dd") }
# Rango A: de ayer a hoy (excluye el día de hoy) y rango B: de hoy a mañana (incluye hoy). Resultados distintos.
Api Get "/reports/permission-requests?desde=$(& $d -1)&hasta=$(& $d 0)" $admin
Api Get "/reports/permission-requests?desde=$(& $d 0)&hasta=$(& $d 1)" $admin
Api Get "/reports/purchase-order-approval-efficiency?desde=$(& $d 0)&hasta=$(& $d 1)" $admin   # segundos
Api Get "/reports/purchase-order-approval-efficiency?desde=$(& $d 0)&hasta=$(& $d 1)" $std     # solo sus órdenes
Status Get "/reports/permission-requests?desde=2026-03-02&hasta=2026-03-01" $admin            # 400 rango invertido
```

El ADMIN ve agregados globales y el STANDARD solo los suyos; sin token, `401`.

### 19.9 Limitaciones conocidas

- **Mindee, estado en el proyecto final:** la cuenta probada respondió `402 Subscription inactive`; no hay una extracción
  real exitosa a través de StockFlow (ver sección 17).
- **Mindee (Práctica 4):** la extracción financiera depende de una clave y un modelo propios de Mindee V2
  (`STOCKFLOW_MINDEE_API_KEY` y `STOCKFLOW_MINDEE_MODEL_ID`, vacíos en `.env.example`). Sin ellos, la API arranca y la
  extracción responde con un error controlado. Su cobertura automática usa un proveedor simulado; el resultado frente
  al servicio real depende de las credenciales del evaluador y no se garantiza aquí. La Práctica 5 no la modifica.
- **SMTP "exactamente una vez":** si el worker cae después de que SMTP acepta el mensaje y antes de marcar `SENT`, ese
  correo puede reenviarse.
- **Datos históricos:** las órdenes anteriores a la Práctica 5 no tienen propietario ni fechas de envío/aprobación; no
  generan avisos y quedan fuera del reporte de eficiencia.

## 20. Auditoría (Asignación 4)

StockFlow conserva un historial de auditoría **inmutable** de nueve acciones sensibles. Solo un ADMIN puede
consultarlo, con `GET /api/v1/admin/audit-logs`. La tabla es `audit_logs` (migración `V6__audit_logs.sql`; V1–V5 no
cambian).

### 20.1 Qué contiene cada registro (RF-AUD-01)

| Campo | Significado |
|---|---|
| `id` | Identificador único del registro (UUID generado por el servidor). |
| `userId` | Usuario que ejecutó la acción, tomado de la sesión (en la recuperación sin sesión, del dueño del token ya validado). |
| `action` | Una de las nueve acciones de la tabla siguiente. |
| `entityType` | `PERMISSION_REQUEST`, `DOCUMENT` o `USER`. |
| `entityId` | Identificador de la entidad afectada. |
| `occurredAt` | Fecha y hora en UTC. |
| `previousValue` / `newValue` | Objeto JSON (JSONB) con **solo** los campos permitidos para esa acción (sección 20.4). |

### 20.2 Cómo provocar cada uno de los nueve eventos

Use las funciones `Api`, `Status`, `Login` y `MailToken` de la [sección 19.2](#192-primer-admin-usuarios-y-tokens) y los
usuarios `$admin` y `$std` (un STANDARD activo). `<id-usuario>` es el `id` que devuelve `GET /admin/users`.

| # | `action` | Cómo provocarlo | `previousValue` → `newValue` |
|---|---|---|---|
| 1 | `PERMISSION_REQUEST_APPROVED` | El STANDARD crea una solicitud (`Api Post "/permission-requests" $std '{"permissionCode":"PURCHASE_ORDER_CREATE"}'`) y un ADMIN la aprueba: `Api Post "/permission-requests/<id>/approve" $admin` | `{"status":"PENDING"}` → `{"status":"APPLIED"}` |
| 2 | `PERMISSION_REQUEST_REJECTED` | Con otra solicitud: `Api Post "/permission-requests/<id>/reject" $admin '{"reason":"<motivo>"}'` | `{"status":"PENDING"}` → `{"status":"REJECTED"}` (el motivo no se copia al historial) |
| 3 | `DOCUMENT_UPLOADED` | `curl.exe -X POST -H "Authorization: Bearer $std" -F "file=@factura.png;type=image/png" "$api/documents"` | `{"exists":false}` → `{"exists":true,"deleted":false,"mediaType":"image/png","sizeBytes":<n>}` |
| 4 | `DOCUMENT_DELETED` | `Invoke-RestMethod -Method Delete -Headers @{Authorization="Bearer $std"} "$api/documents/<id-documento>"` | `{"exists":true,"deleted":false}` → `{"exists":true,"deleted":true}` |
| 5 | `USER_ROLE_CHANGED` | `Api Patch "/admin/users/<id-usuario>/role" $admin '{"role":"ADMIN"}'` | `{"role":"STANDARD"}` → `{"role":"ADMIN"}` |
| 6 | `USER_DEACTIVATED` | `Api Patch "/admin/users/<id-usuario>/status" $admin '{"accountStatus":"DISABLED"}'` | `{"accountStatus":"ACTIVE"}` → `{"accountStatus":"DISABLED"}` |
| 7 | `USER_REACTIVATED` | `Api Patch "/admin/users/<id-usuario>/status" $admin '{"accountStatus":"ACTIVE"}'` | `{"accountStatus":"DISABLED"}` → `{"accountStatus":"ACTIVE"}` |
| 8 | `PASSWORD_RESET_COMPLETED_BY_SELF` | El propio usuario completa la recuperación: `Api Post "/auth/password/forgot" $null '{"email":"<email>"}'`, espere el correo y `Api Post "/auth/password/reset" $null (@{token=(MailToken "<email>"); newPassword="<nueva-clave>"} \| ConvertTo-Json)` | `{"recoveryPending":true,"passwordChanged":false}` → `{"recoveryPending":false,"passwordChanged":true}` |
| 9 | `PASSWORD_RESET_FORCED_BY_ADMIN` | `Api Post "/admin/users/<id-usuario>/force-password-reset" $admin` | `{"passwordResetRequired":<antes>}` → `{"passwordResetRequired":true}` |

Los eventos 8 y 9 se distinguen por `action` y por `userId`: en el 9 el actor es el ADMIN que lo fuerza y la entidad
es el usuario afectado; en el 8 el actor y la entidad son el propio usuario. **Solicitar** la recuperación
(`/auth/password/forgot`) no genera registro: solo lo genera **completarla**. El cambio de contraseña con sesión
(`/auth/password/change`) no es uno de los nueve eventos y no se audita.

Una operación rechazada, idempotente (por ejemplo, pedir el rol que el usuario ya tiene) o revertida **no** crea
registro.

### 20.3 Consultar el historial (RF-AUD-07)

```powershell
Api Get "/admin/audit-logs" $admin                                   # los más recientes primero, página 0, 20 por página
Api Get "/admin/audit-logs?userId=<id-usuario>" $admin               # acciones ejecutadas por ese usuario
Api Get "/admin/audit-logs?entityType=DOCUMENT" $admin               # PERMISSION_REQUEST, DOCUMENT o USER
Api Get "/admin/audit-logs?desde=2026-03-05&hasta=2026-03-06" $admin # el día completo 2026-03-05 (UTC)
Api Get "/admin/audit-logs?desde=2026-03-05T10:00:00Z&hasta=2026-03-05T11:00:00Z" $admin   # una hora concreta
Api Get "/admin/audit-logs?userId=<id>&entityType=USER&desde=2026-03-01&hasta=2026-04-01&page=0&size=50" $admin  # combinados
```

| Parámetro | Regla |
|---|---|
| `userId` | UUID del usuario que ejecutó la acción. Otro valor es `400`. |
| `entityType` | `PERMISSION_REQUEST`, `DOCUMENT` o `USER` (mayúsculas). Otro valor es `400`. |
| `desde` | Inclusivo. `yyyy-MM-dd` (medianoche UTC) o instante ISO-8601 con zona. |
| `hasta` | **Exclusivo**. Mismo formato. `desde` posterior a `hasta` es `400`. |
| `page`, `size` | Página desde 0; `size` de 1 a 100 (por defecto 20). Fuera de rango es `400`. |

Los filtros se combinan con AND y son opcionales. Se usan las convenciones temporales de los reportes (sección 18):
UTC e intervalo `[desde, hasta)`. **Para consultar un día completo, use ese día como `desde` y el día siguiente como
`hasta`** (`desde=2026-03-05&hasta=2026-03-06`); poner el mismo día en ambos devuelve un intervalo vacío. A diferencia de
los reportes, no hay rango por defecto ni límite de 366 días: sin `desde`/`hasta` se devuelve todo el historial,
paginado. Un parámetro desconocido se ignora y nunca cambia el actor.

Respuesta `200`: `{"items":[{"id","userId","action","entityType","entityId","occurredAt","previousValue","newValue"}],"page","size","totalElements","totalPages"}`.

### 20.4 Acceso y representación de los valores

- **ADMIN activo:** `200`. **STANDARD:** `403`. **Sin Bearer válido:** `401`. **Filtros inválidos:** `400`.
- La regla se aplica dos veces: en la configuración HTTP (`SecurityConfig`) y dentro del caso de uso `ListAuditLogs`, que
  vuelve a comprobar en la base que el actor es un ADMIN activo (cubre invocaciones directas y a un ADMIN degradado con
  un token todavía válido).
- `previousValue` y `newValue` son objetos planos con una **lista cerrada de campos por acción** (`status`, `role`,
  `accountStatus`, `exists`, `deleted`, `mediaType`, `sizeBytes`, `recoveryPending`, `passwordChanged`,
  `passwordResetRequired`). Nunca se serializa una entidad completa ni se acepta un campo fuera de la lista. Nunca
  contienen contraseñas, hashes, tokens, enlaces, códigos de recuperación, correos, nombres de archivo ni contenido
  binario: las contraseñas solo se representan con indicadores de estado (`passwordChanged`,
  `passwordResetRequired`). En un alta de documento la inexistencia previa es explícita: `{"exists":false}`.

### 20.5 Atomicidad e inmutabilidad

- **Misma transacción:** cada registro se inserta dentro de la transacción de la operación, después de que esta haya tenido
  éxito. Si la escritura de auditoría falla, se revierte el cambio de negocio (la solicitud sigue `PENDING`, el rol no
  cambia, etc.). El componente que escribe exige una transacción abierta (`MANDATORY`).
- **Subida de documentos:** el binario se guarda antes del commit; si la transacción se revierte (por ejemplo, porque falló
  la auditoría), el archivo físico se descarta tras el rollback.
- **Solo inserción y consulta:** `AuditLogRepository` ofrece únicamente `insert`, `find` y `count`; no existen casos de uso
  ni endpoints de modificación o borrado (`PUT`, `PATCH`, `DELETE`, `POST` sobre `/admin/audit-logs` no existen y la configuración deny-by-default los rechaza con `403`, incluso a un ADMIN). En
  PostgreSQL, un disparador `BEFORE UPDATE OR DELETE` rechaza cualquier `UPDATE` o `DELETE` sobre `audit_logs`.
- **Sin cascada:** `audit_logs` no tiene claves foráneas, así que borrar usuarios, solicitudes o documentos nunca elimina
  historial. El historial se conserva aunque la entidad desaparezca.
- **Dependencias:** el módulo `audit` no depende de ningún módulo de negocio; los módulos de negocio dependen de su puerto
  `AuditTrail`.

### 20.6 Pruebas de la Asignación 4

Las pruebas focalizadas se ejecutan con:

```powershell
.\mvnw.cmd test "-Dtest=AuditEntryTest,ListAuditLogsTest,AuditLogWebTest,AuditedUserAdministrationTest,AuditedPasswordResetTest,AuditedPermissionDecisionsTest,AuditedDocumentOperationsTest"
.\mvnw.cmd verify -Pintegration-test "-Dtest=NONE" "-Dit.test=AuditPersistenceIT" "-Dsurefire.failIfNoSpecifiedTests=false"
```

La suite completa sigue siendo `.\mvnw.cmd clean verify -Pintegration-test`.

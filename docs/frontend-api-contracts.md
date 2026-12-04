# Contratos HTTP usados por la interfaz Angular

La interfaz usa rutas relativas (`/api/v1/...`) en el mismo origen: Nginx (Docker) o el proxy de desarrollo reenvían
a Spring Boot. La autenticación es `Authorization: Bearer <JWT>` (15 minutos, sin cookies ni refresco). El token se
guarda en `sessionStorage`. Los errores son `ProblemDetail` genéricos. Los tipos están en
`frontend/src/app/core/models/api.models.ts` y los servicios en `core/auth` y `core/services`.

`Página` = `{items, page, size, totalElements, totalPages}`; `page >= 0`, `size` de 1 a 100.

| Pantalla | Método y ruta | Petición | Respuesta | Acceso |
|---|---|---|---|---|
| Login | `POST /auth/login` | `{email,password}` | `{accessToken,tokenType,expiresIn}`; `401`, `403` | Público |
| Sesión | `GET /auth/me` | — | `{id,email,role}` | Bearer |
| Cerrar sesión | `POST /auth/logout` | — | `204` | Bearer |
| Registro | `POST /auth/register` | `{email,password}` | `201`; `409` | Público |
| Activación | `POST /auth/activate`, `POST /auth/resend-activation` | `{token}` / `{email}` | `204` / `202` | Público |
| Recuperación | `POST /auth/password/forgot`, `/reset` | `{email}` / `{token,newPassword}` | `202` / `204`; `400` | Público |
| Cambio de contraseña | `POST /auth/password/change` | `{currentPassword,newPassword}` | `204`; `400` | Bearer |
| Usuarios | `GET /admin/users?page&size` | — | Página de `{id,email,role,accountStatus,passwordResetRequired,createdAt,updatedAt}` | ADMIN |
| | `PATCH /admin/users/{id}/role`, `/status` | `{role}` / `{accountStatus}` | `204`; `409` | ADMIN |
| | `POST /admin/users/{id}/force-password-reset` | sin cuerpo | `202`; `409` | ADMIN |
| Permisos | `POST /permission-requests` | `{permissionCode:"PURCHASE_ORDER_CREATE"}` | `201 {id,status}` | Bearer |
| | `GET /permission-requests/pending` | — | Lista `{id,requestedBy,permissionCode,requestedAt}` | ADMIN todas; STANDARD propias |
| | `GET /permission-requests?mine&status&page&size` **(nuevo)** | — | Página con `status,decidedBy,decidedAt,rejectionReason,appliedAt` | ADMIN todas; STANDARD propias |
| | `POST /permission-requests/{id}/approve`, `/reject` | — / `{reason}` (máx. 1500) | `204`; `409` | ADMIN, no propia |
| Órdenes | `GET /purchase-orders?status&page&size` **(nuevo)** | — | Página de `{id,supplierId,ownerId,status,createdAt,submittedAt,approvedAt}` | ADMIN todas; STANDARD propias |
| | `GET /purchase-orders/{id}` **(nuevo)** | — | La orden; `403`, `404` | Igual |
| | `POST /purchase-orders` | `{supplierId?}` | `201 {id}`; `403` sin permiso | Bearer con permiso |
| | `POST /purchase-orders/{id}/submit\|approve\|receive\|cancel` | sin cuerpo | `204`; `403`, `409` | Ver `maquina-de-estados.md` |
| Documentos | `GET /documents` | — | Lista `{id,filename,mediaType,sizeBytes,uploadedAt}` | Propios; ADMIN todos |
| | `POST /documents` | multipart `file` | `201` | Bearer |
| | `GET /documents/{id}/download`, `DELETE /documents/{id}` | — | binario / `204` | Dueño o ADMIN |
| Mindee | `POST /documents/{id}/extract-financial-data`, `GET .../financial-extraction-draft` | — | Borrador `{processingStatus,reviewStatus,supplierName,invoiceNumber,invoiceDate,currency,totalAmount,...}`; `503`, `504` | Dueño o ADMIN |
| Notificaciones | `GET /notifications?read&page&size`, `POST /notifications/{id}/read` | — | Página / aviso | Propias |
| Preferencias | `GET`, `PATCH /notifications/preferences` | `{functionalEmailEnabled}` | igual | Propias |
| Cola de correo | `GET /admin/outbound-emails?state&page&size` | — | Página | ADMIN |
| Reportes | `GET /reports/permission-requests`, `/reports/purchase-order-approval-efficiency` `?desde&hasta&granularity` | — | `{from,to,granularity,scope,groups}` (eficiencia en segundos) | ADMIN global; STANDARD propio |
| Auditoría | `GET /admin/audit-logs?userId&entityType&desde&hasta&page&size` | — | Página de `{id,userId,action,entityType,entityId,occurredAt,previousValue,newValue}` | ADMIN, solo lectura |

## Fechas

El backend usa intervalos `[desde, hasta)` en UTC. La interfaz pide la fecha final **inclusiva** y envía como `hasta`
el día siguiente (`core/services/dates.ts`, con pruebas). Los reportes admiten hasta 366 días.

## Lo que no existe en la API (y por tanto no está en la interfaz)

Edición de órdenes, líneas de orden, proveedores, productos, movimientos de inventario, edición de datos del perfil,
revisión o edición del borrador de Mindee, y modificación o borrado de la auditoría.

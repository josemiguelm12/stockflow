# Guía de demostración — Proyecto final

Requisitos: Docker y Docker Compose. Comandos en PowerShell desde la raíz del repositorio. Los valores `<...>` son
suyos; no versione `.env`.

## 0. Arranque

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
docker compose up --build -d
docker compose ps      # db, smtp, app, outbox-worker, frontend
```

Interfaz: http://localhost:4200 · Mailpit: http://localhost:8025 · API: http://localhost:8080/api/health.
No use `docker compose down -v`: borra los datos.

Primer ADMIN (una sola vez; ver README §10):

```powershell
docker compose run --rm -e STOCKFLOW_ADMIN_BOOTSTRAP_ENABLED=true -e SPRING_MAIN_WEB_APPLICATION_TYPE=none `
  -e STOCKFLOW_ADMIN_BOOTSTRAP_EMAIL=<admin-email> -e STOCKFLOW_ADMIN_BOOTSTRAP_PASSWORD=<admin-password> app
```

Use dos ventanas del navegador (una privada) para tener ADMIN y STANDARD a la vez. La sesión dura 15 minutos.

## 1. Control de acceso (1.0 con permisos)

1. **Crear una cuenta**: registre `<standard-email>`.
2. En Mailpit abra el correo y su enlace: llega a `/activate`; pulse **Activar cuenta** e inicie sesión.
3. **¿Olvidó su contraseña?** → enlace en Mailpit → `/reset-password` → nueva contraseña.
4. El STANDARD no ve Usuarios, Auditoría ni Cola de correo; al escribir `/audit` aparece *Acceso denegado*.
5. Cierre sesión desde el menú superior y use «atrás»: vuelve al login.

## 2. Permisos y módulo de negocio (1.5)

1. STANDARD → **Órdenes de compra** → *Crear orden*: rechazo `403` (sin permiso).
2. STANDARD → **Permisos** → *Solicitar permiso* (haga dos solicitudes para el paso 4).
3. ADMIN → Permisos → *Pendientes de decisión* → **Aprobar** una.
4. Apruebe la segunda: `409` (ya tiene el permiso) y sigue pendiente. **Rechácela** con motivo.
5. STANDARD → crear orden con *Generar* proveedor → **Enviar a revisión**.
6. En *Verificación de reglas del servidor*, intente **Marcar como recibida**: rechazado (`403` para STANDARD; como
   ADMIN, `409` porque falta la aprobación).
7. ADMIN → abra la orden → **Aprobar** → **Marcar como recibida**.
8. En la orden `RECEIVED` (terminal) intente cancelar: `409`.
9. Cree otra orden y **cancélela**.

Cinco funcionalidades protegidas: crear, enviar, aprobar, recibir y cancelar. Además, listado y detalle por propietario.
No existen edición ni líneas de orden.

## 3. Documentos, contenedor y API externa (1.0)

1. **Documentos** → subir un PDF/PNG → descargar → eliminar. Otro STANDARD no lo ve; el ADMIN sí.
2. *Extraer datos*: requiere `STOCKFLOW_MINDEE_API_KEY` y `STOCKFLOW_MINDEE_MODEL_ID` en `.env` y una suscripción
   Mindee activa. Sin clave o sin suscripción se muestra un error controlado (`503`) y el borrador queda *Fallido*.
   **A la fecha de entrega la cuenta probada respondió `402 Subscription inactive`**: reactívela antes de demostrar
   una extracción exitosa.
3. Persistencia: `docker compose down` (sin `-v`) y `docker compose up -d`; usuarios, órdenes y documentos siguen.

## 4. Notificaciones y reportes (2.0)

1. Tras el paso 2, la campana muestra avisos (ADMIN: solicitud creada; STANDARD: decisión y orden aprobada).
2. Marque uno como leído; el contador baja.
3. STANDARD → desactive **correo de avisos funcionales**; repita una solicitud y su decisión: aparece el aviso interno
   y no hay correo nuevo para ese usuario (ADMIN → **Cola de correo**).
4. Fallo SMTP: `docker compose stop smtp`, provoque un evento y observe reintentos y *Fallido* (README §19.6).
5. **Reportes**: consulte los dos con distintos rangos y agrupación. ADMIN ve alcance global; STANDARD solo lo suyo.
   La fecha «Hasta» es inclusiva en la pantalla.

## 5. Auditoría (2.5)

1. ADMIN → **Usuarios**: cambie un rol, desactive, reactive y fuerce nueva contraseña.
2. Complete un restablecimiento propio (paso 1.3), apruebe y rechace permisos, suba y elimine un documento.
3. ADMIN → **Auditoría**: filtre por usuario (UUID), entidad y fechas; abra **Detalle** para ver valores anterior y
   nuevo. No hay edición ni borrado. STANDARD recibe `403`.

## 6. Pruebas (2.0)

```powershell
.\mvnw.cmd clean verify -Pintegration-test
cd frontend; npm ci; npm run typecheck; npm run lint; npm test; npm run build
```

## 7. Historial y README (2.0)

`README.md`, `docs/` (bitácoras, máquina de estados, contratos) y `git log --oneline --graph`.

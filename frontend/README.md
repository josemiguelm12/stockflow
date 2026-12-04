# StockFlow — interfaz web

Angular 21 (componentes standalone, TypeScript estricto, signals, Angular Material, Chart.js).

```powershell
npm ci
npm start          # http://localhost:4200, con proxy de /api a http://localhost:8080
npm run typecheck
npm run lint
npm test
npm run build
```

Con Docker no hace falta Node: desde la raíz, `docker compose up --build -d`.

Estructura: `core/` (sesión, guards, interceptor, servicios y modelos), `shared/` (componentes), `layouts/` y
`features/` (una carpeta por funcionalidad, con carga diferida). Contratos: `../docs/frontend-api-contracts.md`.

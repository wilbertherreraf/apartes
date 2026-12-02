# Importador de Repuestos

Monorepo B2B (Bolivia). **Reglas de negocio y alcance: `AGENTS.md`** — este README solo lista comandos.

| Paquete | Stack | Puerto |
|---|---|---|
| `backend-java` | Spring Boot 3.5 · Java 21 · PostgreSQL + Flyway | 8080 |
| `web-admin-ts` | Vite 6 · React 19 · Tailwind 4 | 5173 |
| `mobile-app-ts` | Expo SDK 52 · React Native · expo-sqlite | 8081 |
| `shared-types` | contratos TS (fuente única de enums) | — |

## Requisitos

- JDK 21, Maven 3.9+
- Node 20.14 + npm 10 (verificado en esta máquina)
- PostgreSQL 15+ con `pg_trgm`

> Node 20.14 es el límite de esta máquina. **Expo SDK 58 exige Node ≥22.13**; no subir de SDK 52 sin actualizar Node primero.

## Instalación

```bash
npm install                 # raiz: workspaces shared-types + web + mobile
```

## Backend

```bash
cd backend-java
mvn test                    # 56 tests, no requiere PostgreSQL
mvn spring-boot:run         # requiere DB arriba
```

Variables de entorno: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `PORT`, `JWT_SECRET` (≥32 bytes, si no el arranque falla). Spring Boot **no** lee `.env`: exportarlas en la shell o en el entorno del despliegue.

Base de datos: crear `repuestos` y usuario; Flyway aplica `V1__init.sql` + `V2__import_excel_and_seed.sql` + `V3__real_profiles_and_currency.sql` + `V4__approver_seed.sql` + `V5__distributor_seed.sql` al arrancar. `ddl-auto: validate` — **el esquema se cambia solo con migraciones nuevas** (`V6__...sql` en adelante).

PostgreSQL local con Docker (probado con 16.16):

```bash
docker run -d --name repuestos-pg -e POSTGRES_DB=repuestos -e POSTGRES_USER=repuestos -e POSTGRES_PASSWORD=repuestos -p 5432:5432 postgres:16-alpine
```

Admin inicial (seed de V2): `admin@importadora.local` / `Cambiar123!`. Cliente demo (seed de V3): `tienda@demo.local` / `Cambiar123!` (PIN `1234`). Aprobador (seed de V4): `aprobador@importadora.local` / `Cambiar123!`. Distribuidor (seed de V5): `distribuidor@importadora.local` / `Cambiar123!`. **Cambiarlos antes de producción.**

## Panel web

```bash
npm run dev -w @importadora/web-admin
npm run typecheck -w @importadora/web-admin
npm run build -w @importadora/web-admin
```

`/api/*` se proxya a `localhost:8080` (ver `vite.config.ts`). No hace falta `VITE_API_BASE_URL` en dev.

Rutas: `/login`, `/` (inicio), `/imports/new` (subir Excel), `/imports/:id` (vista previa + publicar), `/products` (catálogo), `/orders` (pedidos; ADMIN confirma, asigna reparto, entrega y devuelve con PIN, DISTRIBUTOR ve y opera los suyos), `/credits` (cola de créditos), `/payments` (cobros y muestras; DISTRIBUTOR solo lectura de sus cobros). El guard redirige a `/login` si no hay token y bloquea módulos que el rol no puede abrir (APPROVER solo ve Créditos; DISTRIBUTOR ve Pedidos y Cobros).

## Móvil

```bash
npm run start -w @importadora/mobile-app
npm run typecheck -w @importadora/mobile-app
```

`EXPO_PUBLIC_API_BASE_URL` por defecto `http://10.0.2.2:8080` (emulador Android). En dispositivo físico usar la IP LAN.

Flujo: login (tokens en `expo-secure-store`) → catálogo local SQLite (botón **Actualizar** baja todo por páginas) → carrito → elegir tipo (**Pedido** / **A crédito** / **Muestra**) → confirmar (se guarda en `local_orders` + `sync_outbox`, funciona sin red) → pestaña **Envíos** sube la cola y baja el estado real de cada pedido. La pestaña **Ventas** es el POS local: registra ventas propias en `local_sales` con el flag `es_fiscal_siat` (solo control interno) y exporta **CSV** compatible con Excel (`expo-file-system` + `expo-sharing`). El POST es idempotente por `client_uuid`; el servidor fija el precio vigente. Un pedido **a crédito** queda pendiente hasta que el aprobador lo acepta; uno de **muestra** es solo la solicitud (el panel registra la consignación). El inventario propio del cliente sigue solo en SQLite y nunca se sincroniza.

## Orden de verificación antes de commit

```bash
cd backend-java && mvn -q test
npm run typecheck -w @importadora/web-admin
npm run typecheck -w @importadora/mobile-app
```

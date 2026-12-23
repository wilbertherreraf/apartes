# AGENTS.md — Importador de Repuestos (Bolivia)

> **Modo de respuesta al agente**: caveman ultra-terse (sin artículos, sin relleno, fragmentos OK, precisión técnica 100%). Este archivo NO se responde en caveman.

## 0. Repo

Monorepo npm workspaces. Git activo (`main` + `origin`), con commits hasta la migración V7.

| Paquete | Stack | Puerto |
|---|---|---|
| `backend-java` | Spring Boot 3.5.16, Java 21, PostgreSQL 16 + Flyway | 8080 |
| `web-admin-ts` | Vite 6, React 19, Tailwind 4 | 5173 |
| `mobile-app-ts` | Expo SDK 52, React Native, expo-sqlite | 8081 |
| `shared-types` | TS consumido **como fuente** (`src/index.ts`), sin build | — |

- `shared-types` es la fuente única de enums y `ApiProblem`/`Page<T>`; espeja los `CHECK` de SQL. Cambiar un enum = cambiar ambos lados.
- `docs/` está **gitignored** y es dato real del proveedor (2 PDF + 2 XLSX en la raíz de `docs/`, más `docs/specs/` y `docs/superpowers/plans/`). No inventar contenido, no versionar, no tratarlo como fixture.
- `.opencode/` está gitignored: biblioteca de skills vendorizadas, no es código del proyecto.
- Raíz: `package.json` trae deps `@neon/*` y los archivos `neon.ts` / `.neon` que **no se usan** en el código de la app. Ignorarlos. `.env.local` de la raíz tiene variables Neon que Spring **no** lee (usa `DB_URL`/`DB_USER`/`DB_PASSWORD`/`JWT_SECRET`).
- Node 20.14 es el techo de la máquina: Expo SDK 58 exige ≥22.13. No subir SDK sin actualizar Node.

## 1. Comandos (verificados)

Raíz (no hay scripts propios; usar `-w`):

```bash
npm install
npm run dev -w @importadora/web-admin        # 5173, proxy /api -> 8080
npm run typecheck -w @importadora/web-admin
npm run typecheck -w @importadora/mobile-app
npm run build -w @importadora/web-admin      # tsc --noEmit + vite build
npm run start -w @importadora/mobile-app
```

Backend (`cd backend-java`):

```bash
mvn -B -DskipTests compile
mvn test                                     # 191 tests, sin PostgreSQL
mvn -Dtest=PriceCalculatorTest test          # una clase
mvn spring-boot:run                          # requiere DB + JWT_SECRET
```

- **Sin linter/formatter ni runner de tests frontend**: no inventar `npm test`, `npm run lint`, `mvn checkstyle`. Verificación web = `typecheck` + `build`; móvil = `typecheck`.
- Antes de commit: `mvn test` → typecheck web → typecheck mobile.
- `mvn test` no toca PostgreSQL: `RepuestosApplicationTests` excluye DataSource/Flyway/JPA y mockea repositorios con `@MockitoBean`. Un repositorio Spring Data nuevo **debe** mockearse ahí o el contexto falla. La validación real de esquema exige el contenedor.
- PostgreSQL local: `docker run -d --name repuestos-pg -e POSTGRES_DB=repuestos -e POSTGRES_USER=repuestos -e POSTGRES_PASSWORD=repuestos -p 5432:5432 postgres:16-alpine`. Revalidar desde cero: `drop schema public cascade; create schema public;` y reiniciar (Flyway reaplica V1–V7).
- `JWT_SECRET` < 32 bytes aborta el arranque; el default de `application.yml` es solo dev. Spring Boot no lee `.env`.
- Seeds (`Cambiar123!`): `admin@importadora.local`, `aprobador@importadora.local` (APPROVER), `distribuidor@importadora.local` (DISTRIBUTOR), `tienda@demo.local` (CUSTOMER, PIN `1234`). Cambiar en producción.

## 2. Esquema y JPA

- `ddl-auto: validate`: las entidades calzan exacto con Flyway. El esquema **solo** cambia con migración nueva (`V8__*.sql` en adelante). Nunca editar una migración aplicada (checksum).
- `staging_products.error_codes` e `import_profiles.column_map` son `jsonb` (`@JdbcTypeCode(SqlTypes.JSON)`), no `text[]`.
- `order_lines.line_total_bs` es columna generada por PostgreSQL: JPA `insertable=false, updatable=false`.
- Campos opcionales vacíos (`brand`, `referenceOem`, `vehicle`) se guardan `NULL`, nunca `""`: el índice único es `(lower(brand), lower(reference_oem)) WHERE reference_oem IS NOT NULL`.
- Al cambiar la referencia vigente por prevalencia, marcar la anterior con `saveAndFlush`: Hibernate ejecuta INSERT antes que UPDATE en un flush y el índice parcial `supplier_references_current_uk (product_id) WHERE is_current` revienta.
- `orders.client_uuid` único: idempotencia de la cola offline.

## 3. Reglas de negocio

- **Precio**: por `import_profiles.price_currency`. BOB → `cost × (1 + adicion/100)`; USD → `cost × tasa_cambio_usd_bs × (1 + adicion/100)`. `adicion` en porcentaje (20 = 20 %), redondeo `HALF_UP` a 2 decimales, `sale_price_bs` persistido. Flete/aduana/póliza son informativos y **no** afectan el precio.
- **Importación**: solo Excel (PDF_DIGITAL → 422). Primera hoja; cabecera en `header_row`; `column_map` exige `supplierCode`, `description`, `cost` (`costUsd` legado). Códigos bloqueantes: `SUPPLIER_CODE_MISSING`, `DESCRIPTION_MISSING`, `COST_INVALID`, `PIECES_INVALID`, `DUPLICATE_SUPPLIER_CODE`, `ROW_UNPARSEABLE` → fila omitida. Piezas vacías/`-`/`N/A` = 1. `internal_code` = `supplier_code`, colisión → `IMP-<code>`, luego `IMP-<code>-<fila>`.
- Perfiles reales (V3): LISTA GENERAL cabecera fila 2 (`A` descripción, `B` referencia, `C` marca, `D` precio, `E` piezas); PRODUCTOS PDM cabecera fila 14 (`A` código, `B` descripción, `C` precio, `D` marca). Si cambia el proveedor: migración nueva, no editar la DB.
- **Pedidos**: `POST /api/orders` idempotente por `client_uuid`; el servidor fija el precio. `CREDIT` nace `PENDING` y crea su `credit_requests`; aprobar → pedido `CONFIRMED`, rechazar con motivo → `CANCELLED`. `SAMPLE` es solo solicitud: nace `PENDING` y **no** crea fila en `samples`.
- **Cobros**: sin `DELETE` (405); anulación lógica `PUT {voided:true}`. `current_balance` persistido = Σ `order_lines` de pedidos `SALE|CREDIT` en `CONFIRMED|DELIVERED` − Σ pagos vigentes.
- **Muestras**: `CONSIGNMENT` → `SOLD` | `RETURNED`, una sola vez; no mueve stock.
- **Stock** (`OrderStockSupport`): crear pedido reserva el SKU en `MAIN_STORE` con TTL (`reservation_ttl_hours`, default 72; un SKU sin fila `MAIN_STORE` se ignora); `confirm` confirma reserva; `deliver` descuenta (`EXIT`) y marca `FULFILLED` (422 + rollback si no alcanza); `return` repone (`REENTRY`); cancelar cancela reservas.
- **Entrega/devolución**: `POST /api/orders/{id}/deliver|return` `{pin}` exige pedido `CONFIRMED` con distribuidor / `DELIVERED`, PIN BCrypt contra `customers.pin_hash`, y escribe `custody_logs` (`DELIVERY`/`RETURN`).
- **Facturación fuera de alcance**: no emitir facturas ni integrar SIAT. El flag `es_fiscal_siat` del POS es solo control interno.

## 4. Roles

`ADMIN` todo. `APPROVER` solo créditos + lecturas sin saldos/precios. `DISTRIBUTOR` solo lo suyo. `CUSTOMER` solo lo suyo. JWT HS256: claims `role` → `ROLE_*` y `uid`; denegación → **403**.

- `/api/imports/**`: ADMIN.
- `/api/credit-requests/**`: ADMIN, APPROVER.
- `/api/orders/**`: CUSTOMER, ADMIN, DISTRIBUTOR; `confirm` y `distributor` solo ADMIN; `deliver`/`return` ADMIN o DISTRIBUTOR (solo pedidos propios).
- `/api/admin/**`: ADMIN; lecturas de `customers`, `master-products`, `external-suppliers` y `regional-distributors` también APPROVER (sin saldos/precios); lectura de `regional-distributors` también DISTRIBUTOR.
- `GET /api/customers`: solo ADMIN (selector); `GET /api/customers/me`: CUSTOMER.
- `/api/payments`: `GET` ADMIN/DISTRIBUTOR/CUSTOMER (filtrado); `POST|PUT /api/admin/payments`: ADMIN.
- `/api/samples/**`: ADMIN. `/api/distributors`: ADMIN o DISTRIBUTOR.
- `/api/stock/**`: ADMIN salvo `/api/stock/me` (DISTRIBUTOR, sin costos); `/api/reservations` y `/api/admin/{settings,reports}/**`: ADMIN.
- Web: `web-admin-ts/src/lib/modules.ts` espeja los `@PreAuthorize` para menú, tarjetas del inicio y guard de rutas. Cambiar permisos exige tocar backend **y** `modules.ts`. APPROVER ve Productos/Clientes/Proveedores/Distribuidores/Créditos; DISTRIBUTOR ve Pedidos/Cobros.

## 5. Frontend y móvil

- TS strict con `verbatimModuleSyntax` (`import type`) y `noUncheckedIndexedAccess` (array → `T | undefined`).
- `web-admin-ts` importa `shared-types` como fuente TS: no quitar `optimizeDeps.exclude` ni `server.fs.allow: ['..']` de `vite.config.ts`. Metro usa `disableHierarchicalLookup` por el monorepo.
- `web-admin-ts`: `api/` (HTTP), `views/` (páginas), `components/`, `lib/` (`modules.ts` permisos, `session.ts` JWT, `money.ts`, `format.ts`). Vistas: Login, Dashboard, ImportNew, ImportPreview, Products, Customers, CustomerDetail, Suppliers, RegionalDistributors, Users, Orders, Stock, Reports, CreditRequests, Payments.
- Móvil: 4 pestañas por `useState` (Catálogo, Pedido, Ventas, Envíos), sin React Navigation. `src/api`, `src/db`, `src/sync`, `src/sales`, `src/screens`, `src/ui`.
- SQLite (`src/db/database.ts`): `local_products`, `local_inventory`, `local_sales`, `local_orders` + `local_order_lines`, `sync_outbox`, `meta`. `migrateLocal()` solo hace `CREATE TABLE IF NOT EXISTS`: cambiar una tabla existente requiere `ALTER` explícito. Dinero en **centavos INTEGER**, nunca float.
- El inventario del cliente es local y **no** se sincroniza al backend.
- Pedido offline: `local_orders` + `sync_outbox` en la misma transacción con `client_uuid`; reintentar no duplica. Envíos baja `GET /api/orders` y copia `status` a `local_orders` (best effort).
- POS local: `local_sales` no viaja al backend ni toca `stock`; export CSV UTF-8 BOM `;` vía `expo-file-system` + `expo-sharing`.
- Sin emulador en esta máquina: la verificación móvil es `typecheck`. Instalar nativos con `npx expo install <paquete>` (compatibilidad SDK 52), no a mano.

## 6. Gates (confirmar antes de hacer)

- Migraciones nuevas o cualquier cambio de esquema.
- Dependencias nuevas o cambio de stack.
- Dockerfiles, CI y configuración raíz.
- Tocar `.env*`, credenciales o datos de `docs/`.
- No generar documentos fiscales ni integrar SIAT.
- No refactors masivos no solicitados: cambios mínimos y enfocados.

`AGENTS.md` es la única fuente de spec. No crear documentos paralelos; editar aquí.

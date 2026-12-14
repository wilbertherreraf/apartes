# AGENTS.md — Importador de Repuestos (Bolivia)

> **Modo de respuesta al agente**: caveman ultra-terse (sin artículos, sin relleno, fragmentos OK, precisión técnica 100%). Este archivo NO se responde en caveman.

## 0. Estado real del repo (verificado 2026-12-01)

- **Sin `.git`**: no hay commits. `git init` es configuración raíz → requiere confirmación (§1).
- `backend-java/` (Spring Boot 3.5.16, Java 21): **implementado** auth JWT, importación Excel → staging → publish, catálogo, pedidos (`POST/GET /api/orders`, confirmación y asignación de reparto por ADMIN, entrega y devolución con PIN por ADMIN/DISTRIBUTOR), aprobación manual de crédito (`/api/credit-requests`), cobros/muestras (`/api/payments`, `/api/samples`, `/api/customers`) y distribuidores regionales (`/api/distributors` + vista de pedidos/cobros del DISTRIBUTOR). `mvn -DskipTests compile` pasa; `mvn test` corre 56 tests sin PostgreSQL.
- `web-admin-ts/` (Vite 6 + React 19 + Tailwind 4): **implementado** login, importar Excel, vista previa + publicar, catálogo, pedidos de las tiendas (ADMIN confirma, asigna reparto, entrega y devuelve con PIN; DISTRIBUTOR ve y opera los suyos), cola de créditos y cobros/muestras (`views/Login|ImportNew|ImportPreview|Products|Orders|CreditRequests|Payments`, `components/AppShell`). Menú, tarjetas del inicio y guard de rutas salen de `lib/modules.ts` y se filtran por el rol del JWT (`lib/session.ts`): APPROVER solo ve Créditos; DISTRIBUTOR ve Pedidos (entrega/devolución con PIN) y Cobros. Sin runner de tests frontend.
- `mobile-app-ts/` (Expo SDK 52): **implementado** login con `expo-secure-store`, catálogo local SQLite (sync completa por páginas), carrito, pedidos offline con selector `SALE|CREDIT|SAMPLE` y `sync_outbox` idempotente (`client_uuid`), envío al reconectar y bajada del estado real del pedido (`GET /api/orders` → `local_orders.status`). POS local (**Ventas**): registra ventas propias en `local_sales` (centavos, flag `es_fiscal_siat`), historial y export **CSV** (UTF-8 BOM, `;`) vía `expo-file-system` + `expo-sharing`. 4 pestañas: Catálogo, Pedido, Ventas, Envíos. Sin emulador en esta máquina: la verificación es `typecheck`.
- `shared-types/`: enums y `ApiProblem`/`Page<T>`. Espejo de los `CHECK` de SQL: si cambia un enum, cambiar ambos lados.
- `docs/`: **sí existe en la raíz** con insumos reales del proveedor (`359 01042024 EMB.pdf`, `388 09072024 EMB.pdf`, `LISTA GENERAL ACTUALIZADA AL 22-07-2024 PP.xlsx`, `PRODUCTOS PDM AL 11-07-2024 PP.xlsx`). Es dato de negocio, no fixture desechable: no inventar su contenido. Sirve para fijar `import_profiles.column_map`.
- **Node 20.14 es el techo de esta máquina**: Expo SDK 58 exige Node ≥22.13. No subir de SDK 52 sin actualizar Node primero.
- **Esquema validado (2026-11-30)** contra PostgreSQL 16.16 real en Docker (`repuestos-pg`): Flyway aplicó V1–V5 y `ddl-auto: validate` pasó → las entidades JPA calzan con el esquema. E2E con los XLSX reales de `docs/`: LISTA GENERAL 7990 filas → 7988 publicadas / 2 omitidas (1 sin referencia, 1 duplicada); PDM 1396 filas → 1396 publicadas / 0 omitidas. Resultado: 9356 productos, 9384 referencias, exactamente 1 referencia vigente por producto, 27 cambios de precio por prevalencia. Precio verificado: `56.70 Bs × 1.20 = 68.04 Bs`; pedido repetido con el mismo `clientUuid` devuelve el mismo id y total. Ese contenedor es efímero: si no existe, recrearlo y repetir la validación.

- **Crédito validado (2026-11-30)** con backend + PostgreSQL reales: pedido `CREDIT` → solicitud `PENDING` (total 136.08 Bs); aprobar → `APPROVED` + pedido `CONFIRMED`; rechazar con motivo → `REJECTED` + pedido `CANCELLED`; decidir dos veces → 422; motivo en blanco → 422; `CUSTOMER` llamando `/api/credit-requests` → **403**. Desde V4 existe el usuario `aprobador@importadora.local` (APPROVER).

- **Cobros y muestras validados (2026-11-30)** con backend + PostgreSQL reales: pago 100.50 Bs QR → registrado y `current_balance` sigue 0.00; monto 0 y método inválido → 422; cliente inexistente → 404. Muestra → `CONSIGNMENT` con `deliveredAt`; vender → `SOLD`; devolver → `RETURNED` con `returnedAt`; decidir dos veces → 422. `CUSTOMER` → **403** en `/api/payments`, `/api/samples` y `/api/customers`.

- **APPROVER validado (2026-11-30)** con el seed de V4 (`aprobador@importadora.local`): lista y decide `/api/credit-requests` (`approvedBy=3`); recibe **403** en `/api/imports`, `/api/orders` y `/api/payments`.

- **Tipos de pedido móvil validados (2026-11-30)** por API (el móvil no tiene emulador aquí; su verificación es `typecheck`): `CREDIT` → pedido `PENDING` + `credit_requests` PENDING; aprobar → pedido `CONFIRMED` y el `GET /api/orders` del cliente ya lo devuelve así (lo que consume la pestaña **Envíos**). `SAMPLE` → pedido `PENDING` sin fila en `samples` (la consignación se registra en el panel). Reintentar con el mismo `clientUuid` devuelve el mismo pedido con su estado actual.

- **Panel de pedidos y menú por rol (2026-11-30)**: `GET /api/orders` de ADMIN trae `customerName` en todas las filas (vista `/orders`) y el CUSTOMER sigue viendo solo los suyos. El claim `role` del JWT decodifica `ADMIN|APPROVER|CUSTOMER`; `lib/modules.ts` replica los `@PreAuthorize` (APPROVER solo Créditos) y el guard de rutas bloquea el resto por URL.

- **Confirmación de pedidos validada (2026-11-30)**: `POST /api/orders/{id}/confirm` con ADMIN → pedido `SALE`/`SAMPLE` `PENDING` pasa a `CONFIRMED`; reconfirmar → 422; `CREDIT` → 422 (se decide en créditos); CUSTOMER y APPROVER → **403**; pedido inexistente → 404. El CUSTOMER ve el nuevo estado en `GET /api/orders` (lo consume la pestaña **Envíos**).

- **Distribuidor regional validado (2026-11-30)**: V5 crea `Distribuidora Demo` (Cochabamba) y el usuario `distribuidor@importadora.local` (DISTRIBUTOR). `GET /api/distributors` (ADMIN) lista activos; asignar un pedido `PENDING` → 422, uno `CONFIRMED` → devuelve `distributorName`; CUSTOMER asignando → 403. El DISTRIBUTOR ve solo sus pedidos (`total=1`, 0 ajenos) y los cobros de sus pedidos; no puede registrar cobros (403) ni confirmar pedidos (403). CUSTOMER no ve cobros (403) y el CUSTOMER sigue viendo el `distributorName` de su pedido.

- **Entrega con PIN validada (2026-12-01)**: `POST /api/orders/{id}/deliver` `{pin}` (`ADMIN` o `DISTRIBUTOR`) exige pedido `CONFIRMED` **con distribuidor asignado** (si no → 422) y PIN que coincida con `customers.pin_hash` (BCrypt; `1234` del seed de V3 verifica). PIN malo/vacío → 422; CUSTOMER y APPROVER → **403**; un DISTRIBUTOR no puede entregar un pedido ajeno (403); re-entregar → 422. Al entregar: `orders.status = DELIVERED` + fila `custody_logs` (`DELIVERY`, `pin_verified=true`, distribuidor asignado). El CUSTOMER ve `DELIVERED` en `GET /api/orders` (pestaña **Envíos** del móvil). No requiere migración: `custody_logs` y `DELIVERED` ya estaban en V1.

- **Devolución con PIN validada (2026-12-01)**: `POST /api/orders/{id}/return` `{pin}` (`ADMIN` o `DISTRIBUTOR`) exige pedido `DELIVERED` con distribuidor asignado (devolver antes de entregar → 422). PIN malo/vacío → 422; CUSTOMER y APPROVER → **403**; DISTRIBUTOR ajeno → 403; re-devolver → 422. Efecto: `orders.status = CANCELLED` + `custody_logs` (`RETURN`, `pin_verified=true`). El CUSTOMER ve `CANCELLED` en `GET /api/orders`. Sin migración (`custody_logs` ya estaba en V1).

- **POS local móvil (2026-12-01)**: `local_sales` (SQLite, centavos, `es_fiscal_siat`) se llena desde la pestaña **Ventas**; **no** viaja al backend ni toca `stock`. Export CSV (UTF-8 BOM, separador `;`) con `expo-file-system` + `expo-sharing` (aprobados por el usuario). Solo `typecheck`: no hay emulador en esta máquina.

- **ABMs y roles (2026-12-03)**: migración `V6__add_abm_fields.sql` (rename `customers.name` → `owner_name`, `carnet` único, `payments.voided`, índices trigram/B-tree). Backend: `/api/admin/{customers,external-suppliers,master-products,payments,users,regional-distributors}` (ADMIN escribe; APPROVER lee clientes sin saldos, productos sin precios, proveedores y distribuidores activos). `GET /api/customers` queda **solo ADMIN** (selector); APPROVER usa `/api/admin/customers`; CUSTOMER usa `/api/customers/me`. Cobros: sin `DELETE` (405), anulación `PUT {voided:true}`, `current_balance` persistido = deuda `SALE|CREDIT` `CONFIRMED|DELIVERED` − pagos vigentes. DISTRIBUTOR solo ve `payments` con su `received_by_distributor_id`. Web: vistas `Customers|Suppliers|RegionalDistributors|Users` y `Products` convertida en ABM; menú/guard por rol en `lib/modules.ts`.

- **Stock, reservas y reportes (2026-12-04)**: migración `V7__admin_stock_reports.sql` (solo aditiva: `customers.zone`, `stock.min_quantity`, `inventory_movements.note`, `reservations.order_id` + estado `FULFILLED`, tabla `app_settings` con `reservation_ttl_hours=72`). Backend: `/api/stock` (ADMIN; `q`, `locationType`, `distributorId`, `lowStock`), `/api/stock/me` (DISTRIBUTOR, sin costos ni precios), `/api/stock/movements` (ADMIN), `/api/stock/adjustments` (ADMIN; delta ≠ 0, mínimo ≥ 0; escritura atómica + `inventory_movements`), `/api/reservations` (ADMIN), `GET|PUT /api/admin/settings` (`reservation_ttl_hours`, 1–720) y `/api/admin/reports/{summary,sales,receivables,stock,samples,imports,customers}` (ADMIN; los seis tabulares aceptan `format=json|csv`). `OrderStockSupport` reserva `MAIN_STORE` al crear el pedido (TTL configurable), confirma al confirmar, descuenta y cumple reservas al entregar (422 si no alcanza, con rollback) y repone en la devolución. Web: `Stock` (filtros, ajustes, movimientos, TTL), `Reports` (6 pestañas + CSV), ficha `CustomerDetail` (`/customers/:id`, solo ADMIN; APPROVER vuelve a la lista) y cockpit del inicio con 8 tarjetas enlazadas. Validado contra PostgreSQL 16 real: Flyway V1–V7 + `ddl-auto: validate`, suite `mvn test` y smoke E2E de stock/pedido/reportes.

## 0.1 Comandos (verificados)

Raíz — npm workspaces `shared-types`, `web-admin-ts`, `mobile-app-ts`:

- `npm install`
- `npm run dev -w @importadora/web-admin` → 5173, proxy `/api` → 8080
- `npm run typecheck -w @importadora/web-admin`
- `npm run typecheck -w @importadora/mobile-app`
- `npm run build -w @importadora/web-admin` (tsc + vite build)
- `npm run start -w @importadora/mobile-app`
- `npx expo install <paquete>` (dentro de `mobile-app-ts`) para módulos nativos compatibles con SDK 52.

Backend (`cd backend-java`):

- `mvn -B -DskipTests compile` — compilación rápida.
- `mvn test` — smoke test; **no toca PostgreSQL** (mockea repositorios, excluye datasource/flyway/JPA).
- `mvn -Dtest=PriceCalculatorTest test` — una sola clase de test.
- `mvn spring-boot:run` — requiere PostgreSQL arriba y `JWT_SECRET` válido.

Reglas:

- Sin linter/formatter: **no inventar** `npm run lint`, `mvn checkstyle` ni similares.
- Sin runner de tests frontend (no hay vitest/jest): **no inventar** `npm test`. La verificación web es `typecheck` + `build`.
- Orden antes de commit: `mvn test` → typecheck web → typecheck mobile.
- `spring.jpa.hibernate.ddl-auto: validate`: las entidades JPA deben calzar exacto con Flyway. El esquema **solo** cambia con migración nueva (`V8__*.sql` en adelante). **Nunca editar migraciones ya aplicadas** (Flyway falla por checksum).
- `mvn test` no prueba el esquema: al agregar un repositorio Spring Data hay que mockearlo en `RepuestosApplicationTests` (`@MockitoBean`) o el contexto falla; la validación real de esquema exige el contenedor PostgreSQL.
- Para revalidar desde cero: `docker exec repuestos-pg psql -U repuestos -d repuestos -c "drop schema public cascade; create schema public;"` y volver a arrancar (Flyway reaplica V1–V7).
- `JWT_SECRET` debe tener **≥32 bytes** o `JwtConfig` aborta el arranque. El default de `application.yml` es solo para desarrollo.
- Tests que necesiten JPA/DB real: usar Testcontainers (Docker Desktop ya está instalado y operativo en esta máquina; requiere confirmación por ser dependencia nueva).
- `web-admin-ts` importa `shared-types` como fuente TS: no quitar `optimizeDeps.exclude` ni `server.fs.allow: ['..']` de `vite.config.ts`. Metro usa `disableHierarchicalLookup` por el monorepo.

## 0.2 API implementada (`backend-java`)

- `POST /api/auth/login` `{email,password}` → `{accessToken, refreshToken, expiresInSeconds}`.
- `POST /api/auth/refresh` `{refreshToken}` (rota el refresh) y `POST /api/auth/logout`. Login/refresh/logout son públicos.
- `POST /api/imports` (multipart: `file`, `profileId`, `porcentajeAdicion`, `tasaCambioUsdBs`, `fleteTotal?`, `aduanaTotal?`, `polizaTotal?`) → `ImportPreview`.
- `GET /api/imports/profiles` → perfiles activos (puebla el selector del panel).
- `GET /api/imports`, `GET /api/imports/{id}`, `POST /api/imports/{id}/publish` → `PublishSummary`.
- `GET /api/products?q=&page=&size=` → `Page<ProductSummary>` con `salePriceBs` vigente (solo productos activos; ADMIN y CUSTOMER).
- ABM `/api/admin/master-products` (`GET` ADMIN/APPROVER; `POST`/`PUT` ADMIN): lista con `q` (código prefijo, descripción/OEM difusos, marca exacta) y `active`; `internalCode` inmutable en `PUT` (**422** si cambia); ADMIN recibe `costOriginalUsd`, `tasaCambioUsdBs` y `salePriceBs` de la `supplier_reference` del `import_document` `PUBLISHED` más reciente (`null` si no hay); APPROVER no recibe esas claves.
- ABM `/api/admin/external-suppliers` (`GET` ADMIN/APPROVER; `POST`/`PUT` ADMIN) y `/api/admin/regional-distributors` (`GET` ADMIN/APPROVER/DISTRIBUTOR; `POST`/`PUT` ADMIN). `active=false` por un rol no-ADMIN → **403**.
- ABM `/api/admin/users` (solo ADMIN): `password` mínimo 8 (**400**), consistencia `role`↔`customerId`/`distributorId` (**422**), sin auto-desactivación ni auto-cambio de rol, y no se puede desactivar/cambiar el rol al último ADMIN activo (**422**). El email duplicado → **409**. Nunca devuelve `password_hash`.
- `POST /api/orders` `{clientUuid, type?, lines:[{productId, quantity}]}` → `OrderSummary`. Idempotente por `clientUuid`; el **servidor** fija `unit_price_bs` con el precio vigente. `GET /api/orders?page=&size=` lista los del usuario: ADMIN ve todos, CUSTOMER solo los suyos y DISTRIBUTOR solo los que tenga asignados. `OrderSummary` incluye `customerName`, `distributorId` y `distributorName`. Un pedido `CREDIT` nace `PENDING` y crea su `credit_requests` (PENDING). Un pedido `SAMPLE` es **solo solicitud de muestras**: nace `PENDING` y **no** crea fila en `samples` (eso lo hace el panel con `POST /api/samples`). `POST /api/orders/{id}/confirm` (**solo ADMIN**) confirma ventas y muestras `PENDING` → `CONFIRMED`; un pedido `CREDIT` responde 422 (su decisión es `/api/credit-requests`) y decidir dos veces también 422. `POST /api/orders/{id}/distributor` `{distributorId}` (**solo ADMIN**) asigna el reparto a un pedido `CONFIRMED` (si no está confirmado o el distribuidor está inactivo → 422; reasignar es válido). `POST /api/orders/{id}/deliver` `{pin}` (**ADMIN o DISTRIBUTOR**) entrega un pedido `CONFIRMED` con distribuidor asignado: verifica el PIN contra `customers.pin_hash` (BCrypt), pasa el pedido a `DELIVERED` y escribe `custody_logs` (`DELIVERY`); el DISTRIBUTOR solo puede entregar pedidos con su `distributor_id`. `POST /api/orders/{id}/return` `{pin}` (**ADMIN o DISTRIBUTOR**) devuelve un pedido `DELIVERED` (mismas reglas de PIN y de zona): pasa a `CANCELLED` y escribe `custody_logs` (`RETURN`).
- `GET /api/credit-requests?status=&page=&size=` → `Page<CreditRequestSummary>` (cliente, límite y saldo informativos + pedido con líneas). `POST /api/credit-requests/{id}/approve` → solicitud `APPROVED` + pedido `CONFIRMED`; `POST /api/credit-requests/{id}/reject` `{reason}` (obligatorio) → `REJECTED` + pedido `CANCELLED`. Solo se decide una vez (si no está PENDING → 422).
- Todo `/api/imports/**` es `@PreAuthorize("hasRole('ADMIN')")`; `/api/orders/**` es `CUSTOMER`, `ADMIN` o `DISTRIBUTOR` (salvo `confirm` y `distributor`, que exigen `ADMIN`, y `deliver`/`return`, que exigen `ADMIN` o `DISTRIBUTOR`); `/api/credit-requests/**` es `ADMIN` o `APPROVER`; `/api/admin/**` es `ADMIN` (salvo lecturas de clientes/productos/proveedores/distribuidores que también permite `APPROVER`, y la lectura de distribuidores que también permite `DISTRIBUTOR`); `GET /api/customers` es solo `ADMIN` y `GET /api/customers/me` es `CUSTOMER`; `GET /api/payments` es `ADMIN`, `DISTRIBUTOR` o `CUSTOMER` y `POST /api/admin/payments` es `ADMIN`; `/api/samples/**` es `ADMIN`; `/api/distributors` es `ADMIN` o `DISTRIBUTOR`; `/api/stock/**` es `ADMIN` salvo `/api/stock/me` (solo `DISTRIBUTOR`); `/api/reservations` y `/api/admin/{settings,reports}/**` son solo `ADMIN`; `GET /api/admin/customers/{id}/summary` es solo `ADMIN`. JWT HS256: claim `role` → `ROLE_*`, claim `uid` = id de usuario (`CurrentUser.id()`). Una denegación de `@PreAuthorize` responde **403** (`AccessDeniedException` en `ApiExceptionHandler`); el DISTRIBUTOR que intenta entregar/devolver un pedido ajeno recibe 403 desde el servicio.
- `GET /api/customers?q=&page=&size=` → `Page<CustomerSummary>` (selector del panel, solo ADMIN, solo activos: id, `ownerName`, teléfono, límite y saldo). Alimenta los selectores de cobros/muestras. `GET /api/customers/me` → `CustomerResponse` del CUSTOMER autenticado (con saldo y límite, sin PIN). ABM en `/api/admin/customers` (`GET` ADMIN/APPROVER, `POST`/`PUT` ADMIN; APPROVER recibe el JSON sin saldo ni límite).
- `GET /api/distributors` (**solo ADMIN**) → distribuidores activos (`id`, `name`, `zone`); alimenta el selector de reparto del panel.
- `GET /api/payments?voided=&page=&size=` lista por fecha desc: ADMIN ve todo (por defecto solo vigentes), DISTRIBUTOR solo los pagos con su `received_by_distributor_id`, CUSTOMER solo los de su `customer_id`. `voided=true` por un rol no-ADMIN → **403**. `POST /api/admin/payments` `{customerId, amountBs, method: CASH|QR|TRANSFER, orderId?, reference?, paymentDate?}` → `PaymentSummary` (solo ADMIN). `PUT /api/admin/payments/{id}` `{orderId?, amountBs?, method?, reference?, paymentDate?, voided?}` edita o anula; editar/anular recalcula y persiste `customers.current_balance`; un pago ya anulado → **422**; `DELETE` no está mapeado → **405**. Si viene `orderId`, debe existir y pertenecer al cliente (si no, 422).
- `POST /api/samples` `{customerId, productId, quantity}` → `SampleSummary` en `CONSIGNMENT` (con `deliveredAt`). `GET /api/samples?page=&size=` lista desc. `POST /api/samples/{id}/sell` → `SOLD`; `POST /api/samples/{id}/return` → `RETURNED` + `returnedAt`. Solo se decide desde `CONSIGNMENT` (si no, 422). No toca `stock`.
- Stock: `GET /api/stock?q=&locationType=&distributorId=&lowStock=&page=&size=` (ADMIN) → `StockSummary` (cantidad, `reserved` por producto, disponible, mínimo, `daysInStock`, alerta); `GET /api/stock/me` (DISTRIBUTOR) = su ubicación sin `unitCost`/`unitPrice`; `GET /api/stock/movements?productId=` (ADMIN) → bitácora desc; `POST /api/stock/adjustments` (ADMIN) `{productId, locationType, distributorId?, quantityDelta, minQuantity?, note?}` → 422 si falta `productId`/`quantityDelta`, delta 0 o mínimo negativo; 400 si `locationType` inválido; la escritura es atómica y deja fila en `inventory_movements`. `GET /api/reservations?status=&customerId=&page=&size=` (ADMIN) lista reservas (`EXPIRED` se deriva de `expires_at`).
- `GET /api/admin/settings` → `{reservationTtlHours}`; `PUT /api/admin/settings/reservation-ttl-hours` `{hours}` (1–720, fuera de rango → 422). Solo ADMIN.
- `GET /api/admin/reports/summary` → `DashboardSummary` (pedidos pendientes por tipo, créditos por decidir, cobros y entregas del día, cartera total, bajo stock, muestras > 30 días, importaciones en staging). `GET /api/admin/reports/{sales,receivables,stock,samples,imports,customers}` → JSON; con `format=csv` responden `text/csv` UTF-8 (BOM) y `Content-Disposition` (`cartera-<hoy>.csv`, `stock-<hoy>.csv`, `muestras-<from>-<to>.csv`, `importaciones-<hoy>.csv`, `clientes-<from>-<to>.csv`; ventas usa su rango). Fechas por defecto: ventas y clientes usan los últimos 30 días y muestras sin `from`/`to` recorre todo el historial; `from > to` → 422. El SQL de `ReportQueryRepository` va siempre parametrizado (solo `groupBy` se interpola tras validarlo contra lista blanca).
- Filtros por cliente (solo ADMIN): `GET /api/orders?customerId=`, `GET /api/admin/payments?customerId=` y `GET /api/samples?customerId=`; `GET /api/admin/customers/{id}/summary` (solo ADMIN) → ficha 360 (`CustomerSummaryDetail`: cliente, saldo, límite, uso, últimos 20 pedidos/cobros/muestras y muestras abiertas).
- Ciclo de stock del pedido (`OrderStockSupport`): al crear un pedido `SALE|CREDIT|SAMPLE` se reserva el SKU controlado en `MAIN_STORE` con TTL configurable (un SKU sin fila `MAIN_STORE` se ignora y nunca bloquea la creación); `confirm` pasa la reserva a `CONFIRMED`; `deliver` descuenta stock y deja `EXIT` (422 + rollback si no alcanza) y marca la reserva `FULFILLED`; `return` repone con `REENTRY`; cancelar el pedido cancela sus reservas.
- Seed de V2: admin `admin@importadora.local` / `Cambiar123!` (**cambiar en producción**). Seed de V3: cliente demo `tienda@demo.local` / `Cambiar123!` (PIN `1234`, hash BCrypt en `customers.pin_hash`). Seed de V4: aprobador `aprobador@importadora.local` / `Cambiar123!` (rol `APPROVER`, **cambiar en producción**). Seed de V5: distribuidor `distribuidor@importadora.local` / `Cambiar123!` (rol `DISTRIBUTOR`, ligado a `Distribuidora Demo` / Cochabamba; **cambiar en producción**).

## 1. GATE DE ARRANQUE

Estructura monorepo y migraciones `V1__init.sql`, `V2__import_excel_and_seed.sql`, `V3__real_profiles_and_currency.sql`, `V4__approver_seed.sql`, `V5__distributor_seed.sql`, `V6__add_abm_fields.sql` y `V7__admin_stock_reports.sql` ya aprobadas por el usuario. `expo-secure-store`, `expo-file-system` y `expo-sharing` también fueron aprobados (alcance limitado al POS/export).

Siguen requiriendo confirmación explícita:

- migraciones nuevas (`V6__*.sql` en adelante) o cualquier cambio de esquema;
- dependencias nuevas o cambio de stack (en móvil, instalar con `npx expo install <paquete>` para que la versión sea compatible con SDK 52, no a mano en `package.json`);
- Dockerfiles, CI y configuración raíz (incluido `git init`).

## 2. Contexto de negocio

B2B. Importador compra contenedores (Panamá, Chile, China) y distribuye a tiendas familiares pequeñas en departamentos de Bolivia. Negocio basado en confianza: crédito informal, muestras en consignación, logística híbrida (entrega personal, recojo en almacén, distribuidores regionales terceros).

Restricciones del dominio:

- **+15,000 SKUs**. No almacenar imágenes pesadas. Consultas visuales y comprobantes vía Deep Links a WhatsApp.
- **Offline-First** en móvil: SQLite local, sincronización Delta en JSON ligero. Android gama media/baja.
- Usuarios sin experiencia técnica: PWA/app ligera, flujo lineal, botones grandes, sin menús anidados.
- **Inventario del cliente es local (SQLite)**. No se sincroniza al backend; el importador NO lo ve.

## 3. Stack cerrado (no desviarse sin confirmación)

- Backend: Java 17+, Spring Boot 3, Spring Security (JWT), Spring Data JPA, PostgreSQL con `pg_trgm`.
- Panel web: TypeScript + React (Vite) + TailwindCSS.
- Móvil (Tienda Cliente y Distribuidor Regional): TypeScript, React Native (Expo) + Expo SQLite, o PWA.
- Importación: Apache POI (Excel), Apache PDFBox (PDF digital, nunca escaneado).
- Migraciones: Flyway. Despliegue: Docker, Railway / DigitalOcean.

## 4. Reglas de negocio cerradas

| Regla | Decisión |
|---|---|
| Facturación | Fuera de la app. Solo `referencia_factura_externa` opcional. Sin documentos fiscales, sin SIAT. |
| Flag SIAT (POS cliente) | App cliente registra `es_fiscal_siat` en `local_sales`, solo control interno. **No emite facturas, no firma digital, no envía al SIAT.** Export **CSV** de datos crudos (UTF-8 BOM, `;`). |
| Crédito | Aprobación manual por persona (rol `APPROVER`). `PENDING` → `APPROVED`/`REJECTED`. |
| Cobros | `payments` es solo registro (monto, método, fecha, referencia). La anulación es lógica (`voided=true`, sin `DELETE` → **405**). `current_balance` del cliente es **persistido** y lo recalcula el servicio: `Σ(order_lines.line_total_bs)` de pedidos `SALE|CREDIT` en `CONFIRMED|DELIVERED` − `Σ(payments.amount_bs)` con `voided=false`. |
| Muestras | `samples` nace `CONSIGNMENT` con `delivered_at`; termina en `SOLD` o `RETURNED` (con `returned_at`), nunca vuelve atrás. No mueve `stock` ni `inventory_movements`. |
| Precio venta | Por moneda del perfil (`import_profiles.price_currency`). **USD**: `sale_price_bs = cost_original × tasa_cambio_usd_bs × (1 + porcentaje_adicion/100)`. **BOB** (los XLSX de `docs/`): `sale_price_bs = cost_original × (1 + porcentaje_adicion/100)` — la tasa no se usa. `porcentaje_adicion` se guarda en porcentaje (20 = 20 %), no en fracción. Porcentaje y tasa **por cada `ImportDocument`**. Redondeo `HALF_UP` a 2 decimales. |
| Gastos importación | Flete, aduana, póliza = datos informativos en `ImportDocument`. **NO afectan** `sale_price_bs`. Solo reporte de rentabilidad. |
| Prevalencia | Producto (misma referencia + marca) en documento posterior: gana el último publicado. Guardar historial de precios. |
| Catálogo | Se acepta lo que trae Excel/PDF. Sin curaduría masiva. Revisión por excepción en staging. |
| Distribuidores regionales | Terceros independientes, login propio. Solo ven pedidos, cobros y devoluciones de su zona. **Implementado**: el ADMIN asigna el reparto a un pedido `CONFIRMED` (`orders.distributor_id`); el DISTRIBUTOR los lee y los entrega con el PIN del cliente. |

## 5. Flujo de importación (implementado: solo Excel)

1. `POST /api/imports` con archivo + `profileId` + `porcentajeAdicion` + `tasaCambioUsdBs` (+ gastos informativos).
2. El parser lee la **primera hoja**; la cabecera está en `import_profiles.header_row` (1-based) y los datos empiezan en la fila siguiente. Resuelve columnas con `import_profiles.column_map` (campo lógico → letra, p. ej. `{"supplierCode":"A"}`). El costo original se guarda con su moneda (`price_currency` del perfil).
3. Escribe `staging_products` (fila cruda en `raw` + `error_codes`).
4. `GET /api/imports/{id}` devuelve la vista previa con errores por fila.
5. `POST /api/imports/{id}/publish`: crea/actualiza `master_products` + `supplier_references`, calcula `sale_price_bs` y registra `price_history` si el precio cambió.
6. `import_documents.status` → `PUBLISHED`.

Gotchas del parser:

- `column_map` debe traer `supplierCode`, `description` y `cost`; si falta, 422. El nombre viejo `costUsd` se acepta por compatibilidad.
- Los perfiles de V3 son los reales de `docs/`: **LISTA GENERAL (BOB)** cabecera en fila 2, columnas `A=descripción, B=referencia (código y OEM), C=marca, D=precio, E=piezas`; **PRODUCTOS PDM (BOB)** cabecera en fila 14, columnas `A=código, B=descripción, C=precio, D=marca`. Si cambia el formato del proveedor, actualizar el perfil con migración nueva, no a mano en la DB.
- Solo `EXCEL`. Un perfil `PDF_DIGITAL` responde 422 ("por ahora solo se soporta Excel").
- Códigos bloqueantes: `SUPPLIER_CODE_MISSING`, `DESCRIPTION_MISSING`, `COST_INVALID`, `PIECES_INVALID`, `DUPLICATE_SUPPLIER_CODE`, `ROW_UNPARSEABLE`. Toda fila con algún código se **omite** al publicar (cuenta en `skipped`).
- `pieces_per_bundle` vacío o marcador de "no aplica" (`-`, `N/A`, etc.) = 1 **sin error**; no entero positivo = `PIECES_INVALID`.
- `internal_code`: usa `supplier_code`; si ya existe → `IMP-<code>`; si sigue existiendo → `IMP-<code>-<fila>` (+ sufijo numérico).
- Campos opcionales vacíos (`brand`, `referenceOem`, `vehicle`) se guardan como `NULL`, nunca `""`: el índice único `master_products_ref_uk` es `(lower(brand), lower(reference_oem)) WHERE reference_oem IS NOT NULL`, y `""` colisiona entre filas del mismo proveedor (p. ej. PDM, que no trae OEM).
- Prevalencia: mismo `(brand, reference_oem)` case-insensitive actualiza el producto; la referencia anterior pasa a `is_current=false` y se inserta una nueva.
- Al publicar, marcar la referencia anterior usa `saveAndFlush`: Hibernate ejecuta INSERTs antes que UPDATEs en un mismo flush y el índice parcial `supplier_references_current_uk (product_id) WHERE is_current` reventaría con `duplicate key`.

## 6. Modelo de datos (nombres canónicos)

Tablas `snake_case`, código en inglés, comentarios de reglas en español.

```text
users (email, password_hash, role, active, customer_id?, distributor_id?)
refresh_tokens (user_id, token_hash, expires_at, revoked)
external_suppliers
import_profiles (type: EXCEL | PDF_DIGITAL, column_map jsonb, header_row, price_currency: USD | BOB)
import_documents (porcentaje_adicion, tasa_cambio_usd_bs, flete_total, aduana_total, poliza_total, status: STAGING | PUBLISHED | REJECTED)
staging_products (document_id, row_number, raw jsonb, supplier_code, description, brand, compatible_vehicle, reference_oem, cost_original, pieces_per_bundle, error_codes jsonb)
master_products (internal_code, description, brand, compatible_vehicle, reference_oem)
supplier_references (document_id, supplier_code, cost_original, cost_currency: USD | BOB, pieces_per_bundle, sale_price_bs)
price_history (supplier_reference_id, old_sale_price_bs, new_sale_price_bs, changed_at)
stock (product_id, location_type: MAIN_STORE | REGIONAL_DISTRIBUTOR | IN_TRANSIT, distributor_id?, quantity, min_quantity)
reservations (customer_id, product_id, quantity, status: PENDING | CONFIRMED | EXPIRED | CANCELLED | FULFILLED, order_id?, expires_at, created_at)
customers (zone?, informative_credit_limit, current_balance, pin_hash)
app_settings (key, value, updated_at)
orders (customer_id, type: SALE | CREDIT | SAMPLE, status, reference_factura_externa?, client_uuid?, created_at)
order_lines (order_id, product_id, quantity, unit_price_bs)
credit_requests (order_id, status, approved_by, approval_date, rejection_reason)
samples (customer_id, product_id, quantity, status: CONSIGNMENT | SOLD | RETURNED, delivered_at, returned_at)
payments (customer_id, order_id?, amount_bs, method: CASH | QR | TRANSFER, received_by_distributor_id?, payment_date, reference)
regional_distributors (name, zone, active)
custody_logs (order_id, distributor_id, action: DELIVERY | COLLECTION | RETURN, pin_verified, logged_at)
inventory_movements (product_id, location_type, distributor_id?, movement_type: ENTRY | EXIT | REENTRY | TRANSFER, quantity, reference_id?, note?, created_at)
```

- `sale_price_bs` se **persiste** (no solo calcular al vuelo): historial y auditoría.
- `cost_original` + `cost_currency` guardan el monto **tal como viene en el archivo**. No asumir USD por el nombre viejo (`cost_original_usd` se renombró en V3).
- `orders.client_uuid` es único: idempotencia de la cola offline del móvil. `order_lines.line_total_bs` es columna generada por PostgreSQL: JPA nunca la escribe (`insertable=false, updatable=false`).
- `staging_products.error_codes` e `import_profiles.column_map` son **`jsonb`** (V2 migró `error_codes` desde `text[]`); en JPA se mapean con `@JdbcTypeCode(SqlTypes.JSON)`. No escribir SQL asumiendo `text[]`.
- Índices: `master_products(reference_oem)`, `master_products(brand, compatible_vehicle)`, `supplier_references(supplier_code)`; búsqueda textual con `pg_trgm`.
- SQLite móvil (`mobile-app-ts/src/db/database.ts`, no es esquema backend, no hay migraciones): `local_products`, `local_inventory`, `local_sales`, `local_orders` + `local_order_lines`, `sync_outbox`, `meta`. `migrateLocal()` corre el `CREATE TABLE IF NOT EXISTS` al arrancar; para cambiar una tabla existente hace falta un `ALTER` explícito (no se recrea).

## 7. Roles y autenticación

- `ADMIN`: todo el backend.
- `APPROVER`: solo `credit_requests` (aprobar/rechazar) + lectura acotada de `customers` (sin saldos), `master_products` (sin precios), `external_suppliers` y `regional_distributors` activos. **Implementado** en `/api/credit-requests/**` y `/api/admin/*`; usuario seed `aprobador@importadora.local` (V4).
- `DISTRIBUTOR`: solo sus `orders`, `custody_logs`, `payments` de su zona. **Implementado**: `GET /api/orders` (solo pedidos con su `distributor_id`), `GET /api/payments` (solo pagos con su `received_by_distributor_id`; sin OR con pedidos asignados) y `POST /api/orders/{id}/deliver|return` (entrega/devolución con PIN, solo pedidos propios); usuario seed `distribuidor@importadora.local` (V5). Cobros y muestras los sigue registrando el ADMIN.
- `CUSTOMER`: solo sus `orders`, `samples`, `payments`, `reservations`. Implementado: `POST/GET /api/orders` (solo ve sus pedidos) y POS local en el móvil (`local_sales`, no sale del teléfono).
- `customers.pin_hash`: PIN 4–6 dígitos para confirmar entregas/devoluciones; se valida y registra en `custody_logs.pin_verified`.

## 8. Convenciones de código

Backend (Spring Boot):

- Paquetes `com.importadora.repuestos.{controller, service, repository, entity, dto, config, exception}`. Implementaciones en `service/impl`.
- Controller: recibe request, devuelve response. **Cero lógica de negocio.**
- Service: toda la lógica. Interfaces + implementación separadas.
- DTOs separados de entidades JPA. Nunca exponer entidades en controllers.
- Errores globales con `@RestControllerAdvice` (`ApiExceptionHandler`): `NotFoundException` → 404, `BusinessRuleException` → 422, validación → 400, resto → 500 sin filtrar detalle.
- Excel: `ExcelParserServiceImpl` con POI `poi-ooxml` 6.0.0 (versión fijada en `pom.xml`).
- Seguridad: `config/SecurityConfig` (stateless, JWT), `config/JwtConfig` (HS256), `config/CurrentUser` (claim `uid`).

Frontend:

- TypeScript strict, componentes funcionales con hooks (sin class components).
- Separación `api/` (HTTP), `views/` (páginas), `components/` (reutilizables), `types/` (interfaces).
- `tsconfig` activa `verbatimModuleSyntax` (usar `import type` para tipos) y `noUncheckedIndexedAccess` (acceso a arrays da `T | undefined`).
- PWA cliente: catálogo cacheado offline.
- Dinero en SQLite móvil: **centavos `INTEGER`** (`sale_price_cents`, `unit_price_cents`), nunca float.
- Móvil: `src/api` (HTTP + tokens en `expo-secure-store`), `src/db` (SQLite), `src/sync` (catálogo + cola), `src/sales` (export CSV), `src/screens` (pantallas), `src/ui` (estilos). Navegación por `useState` + barra inferior de 4 pestañas (sin React Navigation).
- POS local: `registerLocalSale` inserta una fila por línea en `local_sales` dentro de una transacción; `listLocalSales` alimenta el historial; `exportSalesCsv` (en `src/sales/export.ts`) escribe en `FileSystem.cacheDirectory` y comparte con `expo-sharing`. No requiere red.
- Pedido offline: se guarda en `local_orders` + `sync_outbox` en la **misma transacción**; el POST usa `client_uuid` y el servidor pone el precio. Reintentar nunca duplica. El tipo (`SALE|CREDIT|SAMPLE`) se elige en el carrito y viaja en el payload. Al abrir **Envíos** se baja `GET /api/orders` y se copia `status` a `local_orders` (best effort: sin red se muestra el último estado guardado).

Idioma: identificadores, tablas y columnas en inglés `snake_case`; comentarios de reglas y docs en español.

## 9. Restricciones

- **No generar documentos fiscales**. La app no emite facturas ni integra SIAT. Límite legal explícito.
- No asumir que el usuario final sabe usar un ERP.
- No introducir dependencias nuevas sin confirmación. Equipo con experiencia limitada en operaciones.
- No modificar `.env` ni credenciales.
- `docs/` son insumos reales de proveedor: no inventar su contenido ni tratarlos como fixture desechable.
- No hacer refactors masivos no solicitados. Cambios mínimos y enfocados.
- No enviar código propietario, credenciales ni datos de clientes al modelo sin revisión.
- No crear archivos de configuración raíz (`opencode.json`, `.editorconfig`, CI) sin confirmación: es el gate de §1.

## 10. Fuentes

- **Fuente de verdad**: este archivo. Sin documentos de spec paralelos; no crear copias (`AGENTS2.md`) — editar aquí.

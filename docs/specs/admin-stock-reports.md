# Spec: administración de stock, reservas y reportes (MVP ADMIN)

## 1. Contexto y objetivo

- **Qué se quiere lograr:** dar al `ADMIN` de la importadora control operativo del inventario (stock y reservas) y un panel de información para decidir: qué vender, a quién cobrar, qué reponer y qué distribuidor rinde. Complementa los ABM ya implementados (`docs/specs/add-abms-and-roles.md`) con la ficha 360 del cliente.
- **Módulos afectados:** `backend-java` (entidades, servicios, endpoints, reportes), `web-admin-ts` (vistas, componentes, formato) y `shared-types` (enums espejo de los `CHECK` de SQL). `mobile-app-ts` queda fuera.
- **Migración:** `V7__admin_stock_reports.sql`, aprobada por el usuario. Es la única migración de este alcance.

### Decisiones de negocio fijadas

| Tema | Decisión |
|---|---|
| Reconocimiento de venta | Al **entregar** el pedido (`custody_logs.action = 'DELIVERY'`). |
| Aging de cartera | No se implementa. Solo saldo, uso de límite y días sin pagar. |
| Margen | **Bruto** por SKU (`sale_price_bs − costo`). Flete, aduana y póliza no se asignan por SKU. |
| Zona | Zona del **cliente** (`customers.zone`). |
| Salida de reportes | Pantalla y CSV. |
| Stock y reservas | Entran en el MVP. |
| Control de stock | **Opt-in por SKU** (ver 4.2). |
| Ubicación de descuento | Siempre `MAIN_STORE`. El stock por distribuidor es informativo. |
| TTL de reserva | Lo define el `ADMIN` en horas (`app_settings.reservation_ttl_hours`, default 72). |
| Ficha 360 | Incluida. |

## 2. Alcance

- **Dentro del alcance:**
  - `backend-java`: stock, movimientos de inventario, reservas, ajustes, reportes, settings, filtros por cliente y endpoint de resumen de cliente.
  - `web-admin-ts`: cockpit, vista de stock, vista de reportes, ficha 360, helpers de formato y modales.
  - `shared-types`: `STOCK_LOCATION_TYPES`, `INVENTORY_MOVEMENT_TYPES`, `RESERVATION_STATUSES` (con `FULFILLED`).
  - Migración `V7`.
- **Fuera del alcance (NO modificar):**
  - `mobile-app-ts` (incluye catálogo, carrito y POS).
  - Aging real, condiciones de crédito, vencimientos por pedido.
  - Costo aterrizado por SKU; el margen usa la referencia vigente.
  - Notificaciones push, WhatsApp API, comprobantes fiscales.
  - Cobros registrados por `DISTRIBUTOR` (sigue solo `ADMIN`).
  - Transferencias de stock entre ubicaciones (ver 4.6).
  - Reservas manuales desde la UI; las reservas nacen solo de pedidos.

## 3. Migración V7

Archivo: `backend-java/src/main/resources/db/migration/V7__admin_stock_reports.sql`.

```sql
-- V7: zona de cliente, umbral de bajo stock, cierre de reservas, settings y nota de movimiento.
-- Solo aditivo. No editar V1-V6.

ALTER TABLE customers ADD COLUMN zone text;
CREATE INDEX customers_zone_idx ON customers (zone) WHERE zone IS NOT NULL;

ALTER TABLE stock ADD COLUMN min_quantity int NOT NULL DEFAULT 0 CHECK (min_quantity >= 0);

ALTER TABLE inventory_movements ADD COLUMN note text;

ALTER TABLE reservations DROP CONSTRAINT reservations_status_check;
ALTER TABLE reservations ADD CONSTRAINT reservations_status_chk
    CHECK (status IN ('PENDING','CONFIRMED','EXPIRED','CANCELLED','FULFILLED'));

CREATE TABLE app_settings (
    key        text PRIMARY KEY,
    value      text NOT NULL,
    updated_at timestamptz NOT NULL DEFAULT now()
);

INSERT INTO app_settings (key, value) VALUES ('reservation_ttl_hours', '72');
```

Reglas:

- `customers.zone` es opcional; vacío se guarda como `NULL`, nunca `""`.
- `stock.min_quantity` default `0`; `0` significa "sin alerta".
- `inventory_movements.note` guarda el motivo del ajuste manual.
- `app_settings` es clave/valor; solo se usa `reservation_ttl_hours` en este alcance.
- El `CHECK` de `reservations` debe declararse con el nombre `reservations_status_chk` para que futuras migraciones puedan reemplazarlo sin adivinar.

## 4. Stock

### 4.1. Modelo

- `stock (product_id, location_type, distributor_id?, quantity, min_quantity, updated_at)`; ya existe en V1 salvo `min_quantity`.
- `inventory_movements (product_id, location_type, distributor_id?, movement_type, quantity, reference_id?, note?, created_at)`; ya existe en V1 salvo `note`.
- `location_type`: `MAIN_STORE | REGIONAL_DISTRIBUTOR | IN_TRANSIT`.
- `movement_type`: `ENTRY | EXIT | REENTRY | TRANSFER`. En este alcance solo se generan `ENTRY`, `EXIT` y `REENTRY`.
- Unicidad por `(product_id, location_type, coalesce(distributor_id, 0))` ya existe (`stock_loc_uk`); no se duplica.

### 4.2. Control opt-in

Un SKU está **controlado** cuando existe una fila `stock` con `location_type = 'MAIN_STORE'` para ese producto.

| Caso | Comportamiento |
|---|---|
| SKU controlado, cantidad suficiente | La entrega descuenta y registra `EXIT`. |
| SKU controlado, cantidad insuficiente | La entrega responde **422** y no modifica nada (rollback de la transacción). |
| SKU sin fila `MAIN_STORE` | La entrega no toca stock ni reservas; el pedido se entrega igual. |

Esto permite operar desde el primer día y cargar stock de forma gradual sin bloquear los ~15 000 SKU.

### 4.3. Ajustes manuales

- Endpoint: `POST /api/stock/adjustments` (solo `ADMIN`).
- Request: `{ productId, locationType, distributorId?, quantityDelta, minQuantity?, note? }`.
- `quantityDelta` no puede ser `0` → **422**.
- `locationType = 'REGIONAL_DISTRIBUTOR'` exige `distributorId`; el resto lo prohíbe → **422** (misma regla que `stock_location_chk`).
- `minQuantity` es opcional; si viene, actualiza `stock.min_quantity` en la misma transacción.
- Resultado:
  - `quantityDelta > 0` → movimiento `ENTRY`.
  - `quantityDelta < 0` → movimiento `EXIT`.
  - Se crea la fila `stock` si no existe (cantidad inicial `0` + delta; nunca negativa).
- Descuento atómico, sin leer-luego-escribir:

```sql
UPDATE stock
   SET quantity = quantity + :delta,
       updated_at = now()
 WHERE id = :id
   AND quantity + :delta >= 0
```

Si el `UPDATE` afecta 0 filas → **422** `"Stock insuficiente"`.

### 4.4. Salida de stock

`StockSummary`:

| Campo | Descripción |
|---|---|
| `stockId` | id de la fila `stock` |
| `productId`, `internalCode`, `description`, `brand` | datos del producto |
| `locationType`, `distributorId`, `distributorName` | ubicación |
| `quantity` | existencia física registrada |
| `reserved` | suma de reservas vigentes del producto (`PENDING` no expiradas + `CONFIRMED`) |
| `available` | `quantity − reserved`, nunca menor que `0` en la respuesta |
| `minQuantity` | umbral de alerta |
| `lowStock` | `minQuantity > 0 && available <= minQuantity` |
| `daysInStock` | días desde el último `ENTRY` de esa fila con `quantity > 0`; `null` si no hay `ENTRY` |
| `unitCost` | costo unitario en Bs de la referencia vigente; `null` si no hay |
| `unitPrice` | `sale_price_bs` de la referencia vigente; `null` si no hay |

- `reserved` se calcula por producto, no por ubicación: la reserva retiene `MAIN_STORE`.
- `unitCost = cost_original × (cost_currency = 'BOB' ? 1 : tasa_cambio_usd_bs del documento de la referencia)`.
- `daysInStock` usa `inventory_movements.created_at` del último `ENTRY`; no usa `stock.updated_at`.

### 4.5. Movimientos

- `GET /api/stock/movements?productId=&page=&size=` (solo `ADMIN`), orden `created_at DESC`.
- `MovementSummary`: `id`, `productId`, `internalCode`, `locationType`, `distributorName`, `movementType`, `quantity`, `referenceId`, `note`, `createdAt`.
- Los movimientos generados por pedidos llevan `reference_id = orders.id`.
- Idempotencia de entrega/devolución: la operación de pedido verifica el estado antes de mover stock; reintentar una entrega ya hecha responde **422** y no duplica el movimiento.

### 4.6. Transferencias: excluidas

No se implementa `POST /api/stock/transfers`. Motivo: la entrega descuenta siempre `MAIN_STORE`; mover stock a `REGIONAL_DISTRIBUTOR` dejaría `MAIN_STORE` sin saldo y bloquearía entregas con stock físico en la zona. El ajuste por ubicación (incluida `REGIONAL_DISTRIBUTOR`) sigue disponible para inventario informativo.

## 5. Reservas

### 5.1. Ciclo de vida

| Evento | Transición |
|---|---|
| `POST /api/orders` crea pedido `PENDING` (SKU controlado) | crea reserva `PENDING`, `expires_at = now + ttl_hours` |
| `POST /api/orders/{id}/confirm` | `PENDING` → `CONFIRMED` |
| `POST /api/orders/{id}/deliver` | `CONFIRMED` → `FULFILLED` |
| Crédito rechazado / pedido cancelado antes de entregar | `PENDING` o `CONFIRMED` → `CANCELLED` |
| `expires_at` vencido sin confirmar | se considera liberada; el estado se interpreta como expirada |

Reglas:

- Solo los SKU controlados generan reserva. Un SKU sin fila `MAIN_STORE` no reserva.
- `FULFILLED`, `EXPIRED` y `CANCELLED` son terminales. Una devolución posterior **no** cambia la reserva (ya está `FULFILLED`); el stock vuelve por un movimiento `REENTRY`.
- La expiración es **lazy**: `available` solo cuenta `PENDING` con `expires_at > now()` y `CONFIRMED`. No hay scheduler ni `@EnableScheduling`.
- Una reserva `CONFIRMED` no expira: retiene stock hasta entrega o cancelación. Si el pedido queda abandonado, el `ADMIN` debe cancelarlo (fuera de este alcance) o ajustar stock.
- Las reservas existentes conservan su `expires_at` cuando el `ADMIN` cambia el TTL; el nuevo valor aplica solo a reservas nuevas.

### 5.2. TTL configurable

- `GET /api/admin/settings` (solo `ADMIN`) → `{ "reservationTtlHours": 72 }`.
- `PUT /api/admin/settings/reservation-ttl-hours` `{ "hours": 72 }` (solo `ADMIN`).
- Validación: entero entre `1` y `720`; fuera de rango → **422**.
- Se persiste en `app_settings` con `key = 'reservation_ttl_hours'`; el valor se guarda como texto y se parsea en el servicio.

### 5.3. Consulta

- `GET /api/reservations?status=&customerId=&page=&size=` (solo `ADMIN`, lectura).
- `ReservationSummary`: `id`, `customerId`, `customerName`, `productId`, `internalCode`, `description`, `quantity`, `status`, `effectiveStatus` (`EXPIRED` cuando `PENDING` y vencida), `expiresAt`, `createdAt`.
- No se exponen endpoints de creación, edición ni borrado: la reserva es consecuencia del pedido.

## 6. Integración con pedidos

### 6.1. Creación

`OrderServiceImpl.create`:

1. Resuelve precio vigente por línea (sin cambios).
2. Si el producto está controlado, crea una reserva `PENDING` por línea con el TTL vigente.
3. Todo en la misma transacción del pedido. Si no hay stock disponible, **no se bloquea la creación** (el pedido puede quedar pendiente de reposición); el faltante se ve en el reporte de stock.

### 6.2. Confirmación

`OrderServiceImpl.confirm`:

- Reservas del pedido `PENDING` → `CONFIRMED`.
- Sin reservas (SKU no controlado) no hace nada adicional.

### 6.3. Entrega

`OrderServiceImpl.deliver`, dentro de la transacción existente:

1. Verifica PIN y estado (sin cambios).
2. Por cada línea, si el producto está controlado, descuenta `MAIN_STORE` con el `UPDATE` atómico de 4.3.
3. Si alguna línea controlada no alcanza → **422** y rollback total (ni estado, ni `custody_logs`, ni stock).
4. Escribe un `inventory_movements` `EXIT` por línea, con `reference_id = order.id`.
5. Reservas `CONFIRMED` → `FULFILLED`.
6. `orders.status = DELIVERED` y `custody_logs` `DELIVERY` (sin cambios).

### 6.4. Devolución

`OrderServiceImpl.return`:

1. Verifica PIN y estado `DELIVERED` (sin cambios).
2. Por cada línea de producto controlado, repone `MAIN_STORE` y escribe `inventory_movements` `REENTRY` con `reference_id = order.id`.
3. `orders.status = CANCELLED` y `custody_logs` `RETURN` (sin cambios).

### 6.5. Rechazo de crédito

- `CreditRequestServiceImpl.reject` cancela el pedido y pasa las reservas del pedido a `CANCELLED`.

## 7. API

### 7.1. Stock y reservas

| Método | Ruta | Rol | Respuesta |
|---|---|---|---|
| GET | `/api/stock?q=&locationType=&distributorId=&lowStock=&page=&size=` | `ADMIN` | `Page<StockSummary>` |
| GET | `/api/stock/me?page=&size=` | `DISTRIBUTOR` | `Page<StockSummary>` de su `distributorId` |
| GET | `/api/stock/movements?productId=&page=&size=` | `ADMIN` | `Page<MovementSummary>` |
| POST | `/api/stock/adjustments` | `ADMIN` | `StockSummary` (`201`) |
| GET | `/api/reservations?status=&customerId=&page=&size=` | `ADMIN` | `Page<ReservationSummary>` |
| GET | `/api/admin/settings` | `ADMIN` | `{ reservationTtlHours }` |
| PUT | `/api/admin/settings/reservation-ttl-hours` | `ADMIN` | `{ reservationTtlHours }` |

- `q` busca por `internal_code` (prefijo) y `description`/`brand` (difuso, `pg_trgm`).
- `lowStock=true` filtra `min_quantity > 0 AND available <= min_quantity`.
- `locationType` inválido → **400** (validación de enum en el DTO).
- `distributorId` con `locationType` distinto de `REGIONAL_DISTRIBUTOR` → **422**.

### 7.2. Filtros por cliente

| Método | Ruta | Cambio |
|---|---|---|
| GET | `/api/orders?customerId=&page=&size=` | `customerId` solo se honra para `ADMIN`; `CUSTOMER` y `DISTRIBUTOR` quedan forzados a su alcance actual |
| GET | `/api/admin/payments?customerId=&voided=&page=&size=` | filtro opcional para `ADMIN` |
| GET | `/api/samples?customerId=&page=&size=` | filtro opcional para `ADMIN` |
| GET | `/api/admin/customers/{id}/summary` | ficha 360 |

`CustomerSummaryDetail`:

| Campo | Descripción |
|---|---|
| `customer` | `CustomerAdminSummary` del ABM |
| `balanceBs`, `creditLimitBs`, `creditUsagePct` | saldo persistido, límite informativo y uso |
| `lastPaymentAt`, `daysSinceLastPayment` | último pago vigente |
| `lastOrderAt` | último pedido creado |
| `orders` | últimos 20 pedidos (`OrderSummary`) |
| `payments` | últimos 20 cobros (`PaymentSummary`) |
| `samples` | últimas 20 muestras (`SampleSummary`) |
| `openSamples` | muestras en `CONSIGNMENT` |

- Un `customerId` inexistente → **404**.
- `APPROVER` no accede al resumen: incluye saldos → **403**.
- `DISTRIBUTOR` no accede: solo ve sus pedidos → **403**.

## 8. Reportes

Todos bajo `/api/admin/reports/**`, solo `ADMIN`. Cada uno acepta `format=json|csv` (default `json`).

### 8.1. Reglas comunes

- **Venta** = pedido con `custody_logs.action = 'DELIVERY'` y `logged_at` dentro del rango. El monto es `Σ order_lines.line_total_bs` del pedido.
- **Devolución** = pedido con `custody_logs.action = 'RETURN'` y `logged_at` dentro del rango.
- **Venta neta** = venta bruta − devoluciones. Los pedidos devueltos no se descuentan dos veces: un pedido con `RETURN` aparece en devoluciones y no en ventas brutas del mismo rango.
- Rango por defecto: últimos 30 días (`to = hoy`, `from = hoy − 29 días`). `from > to` → **422**.
- Fechas en ISO-8601 (`YYYY-MM-DD`); se interpretan en UTC, igual que `spring.jpa.properties.hibernate.jdbc.time_zone`.
- Montos en Bs con 2 decimales (`HALF_UP` en los agregados).
- `groupBy` acepta `day | week | month`; otro valor → **422**. Se valida contra lista blanca antes de construir SQL.
- El SQL se escribe con parámetros; nunca se interpola texto del usuario salvo `groupBy` ya validado y columnas de orden de una lista blanca.

### 8.2. `GET /api/admin/reports/summary`

Cockpit. Sin parámetros.

| Campo | Cálculo |
|---|---|
| `pendingOrdersByType` | `{ SALE, CREDIT, SAMPLE }` con `status = 'PENDING'` |
| `pendingCredits` | `{ count, amountBs }` de `credit_requests.status = 'PENDING'` |
| `paymentsToday` | `{ count, amountBs }` de `payments` vigentes con `payment_date = hoy` |
| `deliveredToday` | `{ count, amountBs }` de entregas de hoy |
| `receivablesTotalBs` | `Σ customers.current_balance` |
| `lowStockCount` | filas con `min_quantity > 0 AND available <= min_quantity` |
| `staleSamples` | `{ count, quantity }` de `CONSIGNMENT` con `delivered_at < now() − 30 días` |
| `stagingImports` | documentos `STAGING` |

### 8.3. `GET /api/admin/reports/sales`

Parámetros: `from`, `to`, `groupBy`, `customerId?`, `productId?`, `zone?`.

| Campo | Descripción |
|---|---|
| `totals.amountBs` | venta bruta |
| `totals.units` | unidades vendidas |
| `totals.orders` | pedidos entregados |
| `totals.averageTicketBs` | `amountBs / orders` |
| `totals.returnsAmountBs` | devoluciones del rango |
| `totals.returnsCount` | pedidos devueltos |
| `totals.netAmountBs` | bruta − devoluciones |
| `rows[]` | según `groupBy`: `period` (`2026-12-04`, `2026-W49`, `2026-12`), `amountBs`, `units`, `orders` |
| `topProducts[]` | top 10 por monto: `productId`, `internalCode`, `description`, `units`, `amountBs` |
| `topCustomers[]` | top 10 por monto: `customerId`, `ownerName`, `zone`, `amountBs` |
| `byZone[]` | `zone` (o `"Sin zona"`), `amountBs`, `orders` |

- `zone` filtra por `customers.zone`.
- `productId` filtra pedidos que contengan ese producto; el monto reportado es el de la línea del producto.
- `SAMPLE` no cuenta como venta.

### 8.4. `GET /api/admin/reports/receivables`

Parámetros: `q?`, `zone?`. Sin paginación: un cliente por fila.

| Campo | Descripción |
|---|---|
| `totals.balanceBs` | cartera total |
| `totals.overLimitCount` | clientes con `balance > informative_credit_limit` y límite `> 0` |
| `rows[]` | `customerId`, `ownerName`, `phone`, `zone`, `balanceBs`, `creditLimitBs`, `usagePct`, `lastPaymentAt`, `daysSinceLastPayment` |

- Orden: `balanceBs DESC`.
- `usagePct = balance / limit × 100`; si el límite es `0`, `null`.
- `daysSinceLastPayment`: días desde el último pago vigente; `null` si nunca pagó.
- No hay columnas de 0–30/31–60/61–90/+90: aging está fuera de alcance.

### 8.5. `GET /api/admin/reports/stock`

Parámetros: `lowStock?`, `locationType?`, `zone?` (zona del distribuidor cuando aplica).

| Campo | Descripción |
|---|---|
| `totals.quantity`, `totals.reserved`, `totals.available` | sumas |
| `totals.valueCostBs`, `totals.valueSaleBs` | valorizado a costo y a precio vigente |
| `totals.lowStockCount` | filas en alerta |
| `rows[]` | `StockSummary` de 4.4 más `sold30`, `sold90` |
| `aging[]` | `bucket` (`0-30`, `31-60`, `61-90`, `+90` días), `products`, `quantity` según `daysInStock` |

- `sold30`/`sold90` = unidades con movimiento `EXIT` en los últimos 30/90 días, por producto.
- Productos sin referencia vigente: `unitCost`/`unitPrice` `null` y no suman al valorizado.

### 8.6. `GET /api/admin/reports/samples`

Parámetros: `from?`, `to?` (sobre `delivered_at`).

| Campo | Descripción |
|---|---|
| `totals.consignedQty`, `totals.consignedCount` | muestras `CONSIGNMENT` vigentes |
| `totals.soldQty`, `totals.soldCount` | `SOLD` en el rango |
| `totals.returnedQty`, `totals.returnedCount` | `RETURNED` en el rango |
| `totals.conversionPct` | `soldCount / (soldCount + returnedCount) × 100` |
| `totals.consignedValueBs` | cantidad consignada × `sale_price_bs` vigente |
| `rows[]` | `customerId`, `ownerName`, `productId`, `internalCode`, `quantity`, `status`, `deliveredAt`, `ageDays` |
| `byCustomer[]` | `customerId`, `ownerName`, `consignedQty`, `soldQty`, `returnedQty` |

### 8.7. `GET /api/admin/reports/imports`

Sin parámetros de fecha; lista los últimos 50 documentos.

| Campo | Descripción |
|---|---|
| `rows[]` | `documentId`, `fileName`, `profileName`, `status`, `publishedAt`, `rowsTotal`, `rowsPublished`, `rowsSkipped` |
| `errorCounts[]` | `code`, `count` agregado de `staging_products.error_codes` del documento |
| `priceChanges` | `{ count, increased, decreased }` de `price_history` de los documentos listados |
| `lastPublished` | último documento `PUBLISHED` |

- `rowsTotal` = filas de `staging_products` del documento; `rowsPublished = total − skipped`.

### 8.8. `GET /api/admin/reports/customers`

Parámetros: `from?`, `to?`.

| Campo | Descripción |
|---|---|
| `totals.active`, `totals.inactive`, `totals.newInRange` | clientes por `active` y `created_at` en rango |
| `totals.withoutPurchase60` | activos sin pedidos en 60 días |
| `rows[]` | `customerId`, `ownerName`, `zone`, `active`, `lastOrderAt`, `ordersCount`, `amountBs`, `balanceBs` |

### 8.9. CSV

- `format=csv` responde `Content-Type: text/csv; charset=UTF-8` y `Content-Disposition: attachment; filename="<reporte>-<from>-<to>.csv"`.
- UTF-8 con BOM (`\uFEFF`), separador `;`, salto `\r\n`, comillas dobles con escape `""`.
- La primera fila es el encabezado; los importes van sin separador de miles y con punto decimal.
- Implementación en `com.importadora.repuestos.util.Csv` (sin dependencia nueva). Los reportes anidados (`byZone`, `topProducts`, etc.) no se exportan; el CSV contiene la tabla principal (`rows` + totales).

## 9. Interfaz web

### 9.1. Cockpit (`views/Dashboard.tsx`)

- Tarjetas: pedidos pendientes (por tipo), créditos pendientes (n.º + monto), cobros de hoy, ventas entregadas hoy, cuentas por cobrar, bajo stock, muestras > 30 días, importaciones en staging.
- Cada tarjeta enlaza a su vista o reporte con el filtro aplicado.
- Sin datos: valor `0`, no pantalla vacía.

### 9.2. Stock (`views/Stock.tsx`)

- Tabla: producto, ubicación/distribuidor, cantidad, reservado, disponible, mínimo, días en stock, alerta.
- Filtros: búsqueda, ubicación, “solo bajo stock”.
- Acciones: “Ajustar stock” (modal con delta, mínimo y nota), “Ver movimientos” (modal o panel).
- Campo **Retención de reservas (horas)** con botón Guardar; muestra el valor vigente y valida 1–720 en cliente y servidor.
- Paginación server-side.

### 9.3. Reportes (`views/Reports.tsx`)

- Pestañas: Ventas, Cartera, Stock, Muestras, Importaciones, Clientes.
- Barra común: rango `desde/hasta`, filtro de zona, botón **Exportar CSV**.
- Tabla principal + tarjetas de totales; `topProducts`, `topCustomers` y `byZone` solo en pantalla.
- Estado de carga, vacío (“Sin datos en el período”) y error con reintento.

### 9.4. Ficha 360 (`views/CustomerDetail.tsx`)

- Ruta `/customers/:id`; acceso desde la tabla de `Customers`.
- Encabezado: nombre, teléfono, carnet, zona, estado, saldo, límite y uso.
- Pestañas: Pedidos, Cobros, Muestras.
- Acción WhatsApp: `https://wa.me/591<telefono>?text=...` (sin API ni dependencia); se deshabilita si no hay teléfono.
- Solo lectura: las operaciones se hacen en sus vistas.

### 9.5. Componentes y formato

- `lib/format.ts`: `formatMoney`, `formatDate`, `formatDateTime`, `paymentMethodLabel`, `orderTypeLabel`, `orderStatusLabel`, `sampleStatusLabel`, `locationTypeLabel`.
- `components/Modal.tsx` y `components/ConfirmDialog.tsx`: reemplazan `window.confirm` en `Payments.tsx`.
- `Payments.tsx` deja de mostrar el enum crudo (`CASH|QR|TRANSFER`).
- `lib/modules.ts`: nuevas entradas `Stock` y `Reportes`, solo `ADMIN`; `Customers` mantiene su ruta y la ficha se abre desde la fila.
- Sin librería de componentes ni de iconos nueva.

## 10. Autorización

| Recurso | `ADMIN` | `APPROVER` | `DISTRIBUTOR` | `CUSTOMER` |
|---|---|---|---|---|
| `/api/stock/**` (gestión) | Sí | No (403) | No (403) | No (403) |
| `/api/stock/me` | No aplica | No (403) | Sí | No (403) |
| `/api/reservations` | Sí | No (403) | No (403) | No (403) |
| `/api/admin/settings/**` | Sí | No (403) | No (403) | No (403) |
| `/api/admin/reports/**` | Sí | No (403) | No (403) | No (403) |
| `/api/admin/customers/{id}/summary` | Sí | No (403) | No (403) | No (403) |
| `customerId` en listados | Honrado | No aplica | Ignorado (fuerza su alcance) | Ignorado (fuerza su alcance) |

- Toda denegación responde **403** vía `@PreAuthorize` y `ApiExceptionHandler`.
- El `DISTRIBUTOR` nunca recibe `unitCost` ni datos de otros distribuidores.

## 11. Criterios de aceptación

1. Flyway aplica V1–V7 sobre base limpia y `ddl-auto: validate` arranca sin errores.
2. `POST /api/stock/adjustments` con delta negativo mayor que la existencia → **422**; no deja movimiento ni cambia la cantidad.
3. Ajuste positivo sobre SKU sin fila crea `stock` y movimiento `ENTRY` con la nota.
4. SKU controlado con existencia 5 y pedido de 6: entregar → **422**, pedido sigue `CONFIRMED`, sin `custody_logs`, sin `EXIT`.
5. SKU controlado con existencia 10 y pedido de 3: entregar → `DELIVERED`, stock `7`, un `EXIT` con `reference_id` = pedido, reserva `FULFILLED`.
6. SKU sin fila `MAIN_STORE`: entregar → `DELIVERED` sin movimiento y sin reserva.
7. Devolver un pedido entregado → stock repuesto, movimiento `REENTRY`, pedido `CANCELLED`, reserva sigue `FULFILLED`.
8. Pedido con SKU controlado crea reserva `PENDING`; confirmarlo → `CONFIRMED`; `available` baja en la misma cantidad.
9. Reserva `PENDING` vencida no descuenta de `available` (expiración lazy).
10. `PUT /api/admin/settings/reservation-ttl-hours` con `0` o `721` → **422**; con `48`, una reserva nueva vence en 48 h y una existente conserva su `expires_at`.
11. `GET /api/admin/reports/sales` de un rango con una entrega y una devolución devuelve `amountBs` de la entrega, `returnsAmountBs` de la devolución y `netAmountBs` correcto.
12. `format=csv` devuelve BOM, `;` y encabezado; un valor con `;` o `"` queda escapado.
13. `GET /api/admin/reports/summary` refleja el mismo día: cobro registrado → `paymentsToday` y entrega → `deliveredToday`.
14. `GET /api/orders?customerId=<otro>` como `CUSTOMER` devuelve solo sus pedidos.
15. `GET /api/admin/customers/{id}/summary` como `ADMIN` incluye saldo, últimos pedidos, cobros y muestras; como `APPROVER` → **403**.
16. `DISTRIBUTOR` en `POST /api/stock/adjustments` → **403**; en `GET /api/stock/me` ve solo su ubicación y sin `unitCost`.
17. Web: `typecheck` y `build` limpios; Stock, Reportes y ficha 360 renderizan estados de carga, vacío y error.
18. `Payments.tsx` no muestra `CASH|QR|TRANSFER` y la anulación usa `ConfirmDialog`, no `window.confirm`.

## 12. Riesgos y supuestos

- **Entrega solo desde `MAIN_STORE`:** si el stock físico está en un distribuidor, el pedido se bloquea hasta ajustar `MAIN_STORE`. Es una decisión operativa del usuario, no un defecto; el reporte de stock lo hace visible.
- **Margen aproximado:** usa la referencia vigente, no el costo histórico de la línea. No incluye flete, aduana ni póliza.
- **Reserva `CONFIRMED` sin vencimiento:** un pedido confirmado y nunca entregado retiene stock hasta que se cancele o se ajuste.
- **Pedidos sin cancelación manual:** hoy no hay endpoint de cancelación de `SALE`/`SAMPLE`; la reserva se libera por expiración (solo `PENDING`).
- **Ventas por `custody_logs`:** si un pedido se entrega dos veces por error, el segundo intento responde **422** y no duplica el log.
- **`rowsPublished`** se deriva de staging; no hay contador persistido por documento.

## 13. Verificación

1. `mvn -B verify` — unitarios y `@WebMvcTest` (incluye 403 por rol, validaciones 422 y CSV). Actualizar `RepuestosApplicationTests` con los repositorios nuevos mockeados.
2. `npm run typecheck -w @importadora/web-admin` y `npm run typecheck -w @importadora/mobile-app`.
3. `npm run build -w @importadora/web-admin`.
4. PostgreSQL real: recrear `repuestos-pg` (`drop schema public cascade; create schema public;`), arrancar el backend y confirmar Flyway V1–V7 + `validate`.
5. Smoke E2E por API: ajuste de stock → pedido → confirmar → entregar → devolver; verificar stock, movimientos, reservas, `summary`, `sales` y CSV.
6. Actualizar `AGENTS.md` al cierre (estado del repo, V7, nuevos endpoints y vistas).

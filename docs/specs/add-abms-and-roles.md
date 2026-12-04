# Spec: adicionar ABMs y roles en el proyecto web y backend

## 1. Contexto y objetivo

- **Qué se quiere lograr:** permitir la administración de datos paramétricos mediante operaciones ABM (`ADMIN`) y consultas restringidas por rol (`APPROVER`, `DISTRIBUTOR`, `CUSTOMER`), manteniendo toda la lógica de negocio en la capa `service` y respetando las restricciones del monorepo.
- **Módulos o archivos relacionados:** las modificaciones solo afectan a `backend-java`, `web-admin-ts` y `shared-types` (más la migración Flyway correspondiente previa aprobación humana). Entidades del alcance: `customers`, `external_suppliers`, `master_products`, `payments`, `users`, `regional_distributors` (y lectura de referencia desde `supplier_references` / `import_documents` cuando aplique).

## 2. Alcance

- **Dentro del alcance:**
  - `backend-java`, `web-admin-ts` y `shared-types`.
  - Entidades del alcance: `customers`, `external_suppliers`, `master_products`, `payments`, `users`, `regional_distributors`.
  - Reglas de autorización por rol y ocultamiento de campos sensibles en respuestas del backend.
- **Fuera de alcance (NO modificar):**
  - Implementación en `mobile-app-ts` (incluido auto-registro móvil).
  - Operaciones transaccionales: pedidos (`orders`, `order_lines`), ventas, muestras (`samples`), reservas (`reservations`), solicitudes de crédito (`credit_requests`), custodia (`custody_logs`), movimientos de inventario (`inventory_movements`) y sincronización (`/api/sync/*`). La lectura puntual de `orders` para validar `orderId` en `payments` está permitida (solo lectura, sin modificación).
  - Modificación masiva o por lote manual de precios de venta (se gestiona mediante `import_documents` y `supplier_references`).

## 3. Reglas de negocio y comportamiento esperado

### 3.1. Roles y permisos

El único rol con permisos de escritura/ABM en este alcance es `ADMIN`. Los demás roles tienen acceso de lectura acotado y **nunca** pueden crear, editar ni dar de baja registros en estas entidades.

| Rol | ABM en alcance (`POST`, `PUT`, anulación) | Lectura en alcance |
|---|---|---|
| `ADMIN` | Sí, en todas las entidades del alcance | Acceso completo según reglas de cada entidad |
| `APPROVER` | No | `customers` (sin `currentBalance`, `informativeCreditLimit` ni `pinHash`), `master_products` (sin costos ni precios de venta), `external_suppliers` y `regional_distributors` (solo activos). Sin acceso a `payments` ni `users` |
| `DISTRIBUTOR` | No | Solo sus propios `payments` (`received_by_distributor_id` del usuario autenticado) y `regional_distributors` activos |
| `CUSTOMER` | No | Solo su propio registro en `customers` (`users.customer_id`, incluye `currentBalance` e `informativeCreditLimit`, excluye `pinHash`) y sus propios `payments` (`customer_id`) |

- El filtrado de campos sensibles **siempre se ejecuta en backend** (en capa `service` o DTO/proyección), nunca solo en `web-admin-ts`.
- Si un rol sin permiso intenta una operación de escritura o accede a un recurso/parámetro prohibido, el backend responde `403 Forbidden`.
- En entidades con campo `active`, el listado con `active=false` está reservado exclusivamente a `ADMIN`; si un rol no-`ADMIN` envía `active=false`, el backend responde `403 Forbidden` (no se fuerza silenciosamente el valor por defecto). En `payments`, el parámetro equivalente es `voided=true` y también devuelve `403 Forbidden` para roles no-`ADMIN`.

### 3.2. Reglas específicas por entidad

**`master_products` (y relación con `supplier_references` / `import_documents`):**
- `master_products` gestiona `internal_code`, `description`, `brand`, `compatible_vehicle`, `reference_oem` y `active`.
- `internalCode` es **inmutable tras la creación**. En `PUT`, si el request intenta cambiar `internalCode` respecto al valor actual, el backend responde `422 Unprocessable Entity`. Si se envía el mismo valor, se acepta sin cambios. La corrección de un código interno mal creado se gestiona fuera de esta spec (flujo administrativo aparte).
- Los datos de compra (`cost_original_usd`), la tasa de conversión (`tasa_cambio_usd_bs` desde el `import_document` asociado) y el precio de venta (`sale_price_bs` desde la `supplier_reference`) solo se exponen en la respuesta para `ADMIN`.
- Para `ADMIN`, los campos de precio se obtienen de la `supplier_reference` vinculada al `import_document` **publicado (`PUBLISHED`) más reciente** para ese producto (validando en el código actual cómo se enlaza `supplier_references` con `master_products` e `import_documents`, y resolviendo desempate por fecha/id más reciente si hay múltiples referencias). Si el producto no tiene referencia vinculada, los campos de precio se serializan como `null`.
- Para roles no-`ADMIN`, los campos `costOriginalUsd`, `tasaCambioUsdBs` y `salePriceBs` **no se incluyen** en el DTO de respuesta (se omiten, no se envían como `null`).
- La edición de precios por lote queda excluida de esta spec y se realiza a través del flujo de `import_documents`.

**`customers`:**
- Se agregan en `customers`: `owner_name` (propietario), `phone` (teléfono) y `carnet` (carnet de identidad), además de `active` (`boolean`, default `true`) si no existe.
- Se conservan los campos existentes del modelo (`informative_credit_limit`, `current_balance`, `pin_hash`). `current_balance` no se edita directamente desde el ABM de datos paramétricos.
- `carnet` tiene constraint `UNIQUE` en base de datos. `phone` no es único (puede haber teléfonos compartidos).
- Validaciones en alta/edición:
  - `owner_name`: texto no vacío, longitud entre 2 y 100 caracteres.
  - `phone`: formato Bolivia, 7–8 dígitos con prefijo `+591` opcional (`^(\+591)?[0-9]{7,8}$`).
  - `carnet`: formato Bolivia, 6–8 dígitos con extensión departamental opcional (`^[0-9]{6,8}(-[A-Z]{1,2})?$`).
  - `informativeCreditLimit`: debe ser `>= 0`. Valor negativo devuelve `400 Bad Request`.
- El alta desde el panel web la realiza `ADMIN` sobre `customers` (la creación de usuario en `users` se gestiona en el flujo de usuarios).

**`payments`:**
- Solo `ADMIN` puede crear (`POST`) o modificar/anular (`PUT`) pagos.
- **No existe endpoint `DELETE` para `payments`**. La anulación se realiza exclusivamente vía `PUT` con `voided = true`. Cualquier intento de `DELETE` sobre `/api/admin/payments/{id}` devuelve `405 Method Not Allowed` (el método no está mapeado para ese recurso).
- Al marcar `voided = true`, el registro conserva trazabilidad. Tanto la anulación (`voided = true`) como cualquier modificación de `amountBs` en un pago vigente **disparan el recálculo del `current_balance` del cliente** en la capa `service` (el saldo se persiste, no se deriva en lectura).
- Si un pago ya está anulado (`voided = true`), no puede modificarse ni revertirse mediante `PUT` (`422 Unprocessable Entity`).
- Si `orderId` no es `null`, debe existir en `orders` y pertenecer al mismo `customerId` del pago. Si no se cumple, el backend responde `422 Unprocessable Entity`. Esta validación es **solo lectura** sobre `orders`; no se modifica la entidad.
- `reference` (comprobante) **no es único**. Se permiten múltiples pagos con la misma `reference` (caso de pagos parciales con un mismo comprobante). No se aplica constraint `UNIQUE` ni validación de duplicidad.
- `DISTRIBUTOR` solo lee pagos asociados a su `distributor_id`; `CUSTOMER` solo lee pagos de su `customer_id`; `APPROVER` no tiene acceso a `payments` (`403 Forbidden`).

**`users`:**
- Solo `ADMIN` puede crear, editar, activar/desactivar o asignar/cambiar el `role` de un usuario.
- Al crear (`POST`), `password` es obligatorio (se hashea en backend). Al editar (`PUT`), `password` se omite o solo se actualiza si se envía explícitamente.
- `password` debe tener **mínimo 8 caracteres**. Si no cumple, el backend responde `400 Bad Request`. No se exige complejidad adicional (mayúsculas, símbolos) en esta spec.
- Reglas de consistencia rol↔referencia:
  - Si `role = CUSTOMER`, `customerId` es obligatorio y debe referenciar un `customer` con `active = true`. `distributorId` debe ser `null`.
  - Si `role = DISTRIBUTOR`, `distributorId` es obligatorio y debe referenciar un `regional_distributor` con `active = true`. `customerId` debe ser `null`.
  - Si `role = ADMIN` o `APPROVER`, ambos `customerId` y `distributorId` deben ser `null`.
  - Violación de estas reglas devuelve `422 Unprocessable Entity`.
- Un usuario `ADMIN` **no puede desactivarse a sí mismo** (`active = false`) ni **cambiarse su propio `role`** a otro rol distinto de `ADMIN` (`422 Unprocessable Entity`).
- No se puede desactivar ni cambiar de rol al último `ADMIN` activo del sistema (`422 Unprocessable Entity`).

**`external_suppliers` y `regional_distributors`:**
- `ADMIN` realiza alta, edición y baja lógica (`active = false`).
- `ExternalSupplierRequest` incluye los campos editables de la entidad `ExternalSupplier` en `backend-java`, excluyendo `id` y timestamps de auditoría. Al menos: `name` (obligatorio, 2–150 caracteres), `country` (opcional, texto), `active` (opcional, default `true`). Si la entidad existente tiene campos adicionales editables, el request los incluye con sus validaciones correspondientes definidas en la entidad.
- `RegionalDistributorRequest` incluye: `name` (obligatorio, 2–150 caracteres), `zone` (obligatorio, 2–100 caracteres), `active` (opcional, default `true`).
- `APPROVER` tiene lectura de registros activos (`active = true`); `DISTRIBUTOR` tiene lectura de `regional_distributors` activos.

### 3.3. Borrado lógico y filtrado `active` / `voided`

- Las entidades con estado `active` (`customers`, `master_products`, `users`, `external_suppliers`, `regional_distributors`) usan `active = true` por defecto al crear si no se especifica.
- `payments` no usa `active`; usa `voided` (`boolean`, default `false`).
- No se realiza borrado físico en tablas con historial o relaciones.
- Los listados filtran por `active = true` (o `voided = false` en `payments`) por defecto. Solo `ADMIN` puede solicitar `active = false` o `voided = true`; para roles no-`ADMIN`, el backend responde `403 Forbidden` si se envía `active=false` o `voided=true`.

### 3.4. Migración de base de datos

- Agregar `owner_name`, `phone`, `carnet` a `customers`, el constraint `UNIQUE` sobre `carnet`, y `active` (o `voided` en `payments`) donde falte requiere una nueva migración Flyway `V{n}__add_abm_fields.sql`.
- La migración también incluye el constraint `UNIQUE` sobre `users.email` y `master_products.internal_code` **si no existen ya**. El agente debe verificar el esquema actual antes de proponer el SQL.
- El agente debe proponer el SQL y **esperar confirmación humana explícita** antes de crear el archivo de migración.

## 4. Contrato de datos / API / Interfaz

### 4.1. Rutas y paginación

- Rutas base: `/api/admin/{recurso}` para operaciones de administración (`customers`, `external-suppliers`, `master-products`, `payments`, `users`, `regional-distributors`), verificando cómo están configuradas las rutas de seguridad en `backend-java` y aplicando `@PreAuthorize` / reglas de rol en backend para que `APPROVER`, `DISTRIBUTOR` y `CUSTOMER` solo accedan a las lecturas autorizadas.
- Listados: `GET /api/admin/{recurso}?page={n}&size={m}&q={filtro}&active={bool}`.
  - `page`: entero `>= 0` (default `0`).
  - `size`: entero entre `1` y `100` (default `20`, máximo `100`; `size > 100` devuelve `400`).
  - `q`: búsqueda textual opcional según entidad.
  - `active`: booleano opcional (default `true`; `false` solo para `ADMIN`, `403` para otros roles).
- Para `payments`, el parámetro de filtro es `voided` (default `false`; `true` solo para `ADMIN`, `403` para otros roles). No se aplica `active` a `payments`.
- **Operadores de búsqueda `q` por entidad:**
  - `master_products`: `internal_code` (exacto / `LIKE 'prefix%'`), `description` (difuso con `pg_trgm` sobre índice GIN), `brand` (exacto), `reference_oem` (difuso con `pg_trgm` sobre índice GIN).
  - `customers`: `owner_name` (difuso con `pg_trgm`), `phone` (exacto), `carnet` (exacto).
  - `external_suppliers` / `regional_distributors`: `name` (difuso con `pg_trgm`).
  - `users`: `email` (exacto).
  - `payments`: `reference` (búsqueda exacta o prefijo, definida en el repositorio correspondiente).

### 4.2. DTOs de request

- `CustomerRequest`: `ownerName`, `phone`, `carnet`, `informativeCreditLimit` (`>= 0`), `active` (opcional, default `true`).
- `ExternalSupplierRequest`: `name` (obligatorio, 2–150 caracteres), `country` (opcional), `active` (opcional, default `true`), más los campos editables adicionales definidos en la entidad `ExternalSupplier` existente.
- `MasterProductRequest`: `internalCode` (obligatorio en `POST`; en `PUT` solo se acepta si coincide con el actual, si difiere → `422`), `description`, `brand`, `compatibleVehicle`, `referenceOem`, `active` (opcional, default `true`).
- `PaymentRequest`: `customerId`, `orderId` (opcional; si no es `null`, debe existir y pertenecer al `customerId`), `amountBs` (`> 0`), `method` (`CASH | QR | TRANSFER`), `reference` (no único), `paymentDate`, `voided` (booleano, principalmente en edición).
- `UserRequest`: `email`, `role` (`ADMIN | APPROVER | DISTRIBUTOR | CUSTOMER`), `active` (opcional, default `true`), `password` (requerido en `POST`, mínimo 8 caracteres), `customerId` (opcional, obligatorio si `role = CUSTOMER`), `distributorId` (opcional, obligatorio si `role = DISTRIBUTOR`).
- `RegionalDistributorRequest`: `name` (obligatorio, 2–150 caracteres), `zone` (obligatorio, 2–100 caracteres), `active` (opcional, default `true`).

### 4.3. DTOs de response (filtrado en backend)

- `MasterProductResponse`:
  - Campos base siempre presentes: `id`, `internalCode`, `description`, `brand`, `compatibleVehicle`, `referenceOem`, `active`.
  - Solo para `ADMIN`: `costOriginalUsd`, `tasaCambioUsdBs`, `salePriceBs`. Corresponden a la `supplier_reference` del `import_document` publicado más reciente. Si no hay referencia vinculada, se serializan como `null`.
  - Para roles no-`ADMIN`: los tres campos de precio **se omiten** del JSON (no se envían como `null`).
- `PaymentResponse`:
  - `ADMIN`: todos los campos del pago, incluido `voided`.
  - `DISTRIBUTOR`: solo pagos donde `received_by_distributor_id` coincide con el suyo.
  - `CUSTOMER`: solo pagos donde `customer_id` coincide con el suyo.
  - `APPROVER`: `403`.
- `CustomerResponse`:
  - `ADMIN`: todos los campos, incluidos `informativeCreditLimit` y `currentBalance`.
  - `APPROVER`: `id`, `ownerName`, `phone`, `carnet`, `active`. Sin `currentBalance`, sin `informativeCreditLimit`, sin `pinHash`.
  - `CUSTOMER`: su propio registro con `id`, `ownerName`, `phone`, `carnet`, `active`, `informativeCreditLimit`, `currentBalance`. Sin `pinHash`.
- `UserResponse`: `id`, `email`, `role`, `active`, `customerId`, `distributorId`. Nunca incluye `password_hash` ni `refresh_tokens`.
- **Nota sobre `shared-types`**: los tipos en `shared-types` se mantienen **manualmente** en sincronía con los DTOs de `backend-java`. No se introduce generación automática (OpenAPI, codegen) en esta spec. Los campos sensibles son opcionales en la interfaz (`costOriginalUsd?: number`, `salePriceBs?: number`, etc.) para reflejar su ausencia en respuestas de roles no-`ADMIN`.

### 4.4. Códigos de error y validaciones

- `400 Bad Request`: formato inválido (teléfono o carnet fuera del regex, `amountBs <= 0`, `informativeCreditLimit < 0`, `password` con menos de 8 caracteres, campos obligatorios faltantes, `size > 100`).
- `403 Forbidden`: rol sin permiso para la acción, recurso o parámetro solicitado (`active=false` o `voided=true` por no-`ADMIN`).
- `404 Not Found`: id inexistente.
- `405 Method Not Allowed`: `DELETE` sobre `/api/admin/payments/{id}` (no mapeado).
- `409 Conflict`: duplicidad de clave única (`email` en `users`, `internal_code` en `master_products`, `carnet` en `customers`).
- `422 Unprocessable Entity`: violación de regla de negocio (auto-desactivación o auto-cambio de rol del usuario autenticado, desactivar/quitar rol al último `ADMIN` activo, inconsistencia `role`↔`customerId`/`distributorId`, editar o revertir un pago ya anulado con `voided = true`, cambio de `internalCode` en `PUT`, `orderId` que no existe o no pertenece al `customerId`).

## 5. Pruebas y criterios de aceptación

### 5.1. Criterios por entidad

**`customers`:**
1. `ADMIN` lista paginado (`size <= 100`) y filtra con `q` por `ownerName`, `phone` o `carnet` con el operador definido en 4.1.
2. `ADMIN` crea cliente válido con `ownerName`, `phone` y `carnet` → `201 Created`.
3. `ADMIN` edita cliente válido → `200 OK`.
4. `ADMIN` realiza borrado lógico (`active = false`) → el registro no aparece en listados por defecto (`active = true`).
5. `phone` o `carnet` inválido → `400 Bad Request`.
6. `carnet` duplicado → `409 Conflict`.
7. `informativeCreditLimit` negativo → `400 Bad Request`.
8. `APPROVER` intenta crear, editar o eliminar → `403 Forbidden`.
9. `APPROVER` lista y **no recibe** `currentBalance`, `informativeCreditLimit` ni `pinHash` en el JSON.
10. `CUSTOMER` consulta su propio registro y **sí recibe** `currentBalance` e `informativeCreditLimit`, pero **no** `pinHash`.
11. Rol no-`ADMIN` envía `active=false` → `403 Forbidden`.

**`master_products`:**
1. `ADMIN` lista paginado y filtra con `q`; recibe `costOriginalUsd`, `tasaCambioUsdBs` y `salePriceBs` cuando exista `supplier_reference` vinculada (`import_document` publicada más reciente); `null` si no existe.
2. `APPROVER` lista productos y su respuesta JSON **no contiene** las claves `costOriginalUsd`, `tasaCambioUsdBs` ni `salePriceBs` (verificado por ausencia de clave, no por `null`).
3. `APPROVER` intenta crear, editar o eliminar → `403 Forbidden`.
4. `ADMIN` crea producto con `internalCode` duplicado → `409 Conflict`.
5. `ADMIN` intenta cambiar `internalCode` en `PUT` → `422 Unprocessable Entity`.
6. `ADMIN` envía el mismo `internalCode` en `PUT` → `200 OK` (sin cambios en el código).
7. Búsqueda `q` por `description` usa índice GIN (`pg_trgm`); búsqueda por `internal_code` usa índice B-tree.

**`payments`:**
1. `ADMIN` crea pago válido (`amountBs > 0`, método válido) → `201 Created`.
2. `ADMIN` edita pago válido (incluyendo cambio de `amountBs`) → `200 OK` y recalcula `current_balance` del cliente.
3. `ADMIN` anula pago (`voided = true`) → conserva trazabilidad y **recalcula** `current_balance` del cliente.
4. `ADMIN` intenta modificar un pago ya anulado (`voided = true`) → `422 Unprocessable Entity`.
5. `ADMIN` intenta `DELETE` sobre `/api/admin/payments/{id}` → `405 Method Not Allowed`.
6. `ADMIN` crea pago con `orderId` inexistente → `422 Unprocessable Entity`.
7. `ADMIN` crea pago con `orderId` que pertenece a otro `customerId` → `422 Unprocessable Entity`.
8. `ADMIN` crea dos pagos con la misma `reference` → `201 Created` (no se bloquea duplicidad de `reference`).
9. `APPROVER` intenta leer, crear, editar o anular pagos → `403 Forbidden`.
10. `DISTRIBUTOR` solo obtiene pagos asignados a su `distributor_id`.
11. `CUSTOMER` solo obtiene pagos con su `customer_id`.
12. Rol no-`ADMIN` envía `voided=true` → `403 Forbidden`.

**`users`:**
1. `ADMIN` crea usuario con rol válido y referencias consistentes → `201 Created`.
2. `ADMIN` crea usuario con `email` duplicado → `409 Conflict`.
3. `ADMIN` crea usuario con `password` de menos de 8 caracteres → `400 Bad Request`.
4. `ADMIN` intenta desactivarse a sí mismo o cambiar su propio rol a uno distinto de `ADMIN` → `422 Unprocessable Entity`.
5. `ADMIN` intenta desactivar o cambiar de rol al último `ADMIN` activo → `422 Unprocessable Entity`.
6. `ADMIN` crea `CUSTOMER` sin `customerId` → `422 Unprocessable Entity`.
7. `ADMIN` crea `DISTRIBUTOR` sin `distributorId` → `422 Unprocessable Entity`.
8. `ADMIN` crea `ADMIN` o `APPROVER` con `customerId` o `distributorId` no nulos → `422 Unprocessable Entity`.
9. `APPROVER` intenta operaciones de `users` → `403 Forbidden`.

**`external_suppliers` y `regional_distributors`:**
1. `ADMIN` realiza alta, edición y borrado lógico (`active = false`).
2. `ADMIN` crea `external_supplier` sin `name` → `400 Bad Request`.
3. `ADMIN` crea `regional_distributor` sin `zone` → `400 Bad Request`.
4. `APPROVER` consulta registros activos; intentos de escritura devuelven `403 Forbidden`.
5. `DISTRIBUTOR` consulta `regional_distributors` activos; intentos de escritura devuelven `403 Forbidden`.

### 5.2. Criterios transversales

1. Paginación activa en listados con tope de `100` elementos por página (`size > 100` → `400`).
2. Borrado lógico en entidades con `active` y anulación vía `voided` en `payments` (sin borrado físico; `DELETE` en `payments` → `405`).
3. Verificación en pruebas de que los campos sensibles **no aparecen como claves** en el JSON para roles no autorizados (no basta con que sean `null`).
4. Pruebas unitarias en capa `service` y pruebas de integración para `400`, `403`, `404`, `405`, `409` y `422`.
5. El tipado en `shared-types` refleja los DTOs por rol: los campos sensibles son **opcionales** en la interfaz (`costOriginalUsd?: number`, `salePriceBs?: number`, etc.), se mantienen manualmente sin generación automática, y `web-admin-ts` compila sin asumir su presencia.
6. `mvn verify` en `backend-java` y `npm run typecheck` en `web-admin-ts` / `shared-types` superados sin errores.

## 6. Restricciones de operación para agentes de IA

### Always do
- Leer `AGENTS.md` y el código existente del módulo objetivo antes de modificar cualquier archivo.
- Implementar toda la lógica de negocio, validaciones de reglas y filtrado de campos sensibles por rol en la capa `service` (y DTOs/proyecciones asociadas).
- Ejecutar `mvn verify` y `npm run typecheck` tras completar los cambios.

### Ask first (requiere confirmación humana)
- Crear la migración Flyway `V{n}__add_abm_fields.sql` (agregar `owner_name`, `phone`, `carnet` a `customers`; constraint `UNIQUE` en `carnet`; `active` en entidades que lo requieran; `voided` en `payments`; verificar y agregar `UNIQUE` en `users.email` y `master_products.internal_code` si no existen).
- Modificar campos de entidades o restricciones de base de datos.
- Agregar nuevas dependencias.
- Modificar la lógica de sincronización en `/api/sync/*`.

### Never do (prohibición absoluta)
- Modificar archivos de migración Flyway ya ejecutados.
- Ejecutar `DROP TABLE`, `ALTER TABLE` o cualquier sentencia DDL/DML directa contra la base de datos.
- Ejecutar `flyway repair` o `flyway clean`.
- Modificar `.env` o archivos de credenciales.
- Colocar lógica de negocio o reglas de autorización/filtrado de campos sensibles directamente en `Controller` o en el frontend.
- Exponer `costOriginalUsd`, `tasaCambioUsdBs` o `salePriceBs` en respuestas para roles distintos de `ADMIN`.
- Incluir `pinHash` en cualquier respuesta de API.
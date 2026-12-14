# Administración de stock, reservas y reportes (MVP ADMIN) — Plan de implementación

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dar al `ADMIN` control de stock/reservas y un panel de reportes (cockpit, ventas, cartera, stock, muestras, importaciones, clientes) más la ficha 360 del cliente, sin tocar el móvil.

**Architecture:** V7 agrega `customers.zone`, `stock.min_quantity`, `inventory_movements.note`, `reservations.order_id` y `app_settings`. El backend suma entidades JPA para `stock`, `reservations`, `inventory_movements` y `app_settings`, un `OrderStockSupport` que centraliza reservar/confirmar/entregar/devolver, y un `ReportQueryRepository` con `JdbcTemplate` (solo lectura) para los agregados. El panel web suma vistas `Stock`, `Reports` y `CustomerDetail` reutilizando el patrón de `api/` + `views/`.

**Tech Stack:** Java 21, Spring Boot 3.5.16, Spring Data JPA, PostgreSQL 16 + `pg_trgm`, Flyway, JdbcTemplate (incluido en `spring-boot-starter-data-jpa`), React 19 + Vite 6 + Tailwind 4, TypeScript strict.

**Spec:** `docs/specs/admin-stock-reports.md`

## Global Constraints

- Única migración: `V7__admin_stock_reports.sql`. **No editar V1–V6** (Flyway checksum).
- Desvío aprobado por el usuario sobre el SQL del spec: `reservations` recibe `order_id bigint REFERENCES orders(id)` + índice, porque sin él no se pueden mover las reservas de un pedido.
- Decisión aprobada: los pedidos `SAMPLE` también reservan y descuentan stock como `SALE`/`CREDIT`.
- `mobile-app-ts` fuera de alcance: no se modifica.
- Sin dependencias nuevas ni librerías de UI/iconos.
- Dinero: `BigDecimal`, redondeo `HALF_UP` a 2 decimales en agregados; porcentajes a 2 decimales.
- Fechas: ISO-8601 `YYYY-MM-DD`, interpretadas en UTC (`hibernate.jdbc.time_zone: UTC`).
- Errores: `BadRequestException` → 400, `NotFoundException` → 404, `BusinessRuleException` → 422, denegación `@PreAuthorize` → 403.
- Endpoints nuevos de gestión/reportes: solo `ADMIN`; `/api/stock/me`: solo `DISTRIBUTOR`.
- `spring.jpa.hibernate.ddl-auto: validate`: cada columna nueva necesita su campo JPA exacto.
- Tests: `mvn test` sin PostgreSQL; repositorios nuevos mockeados en `RepuestosApplicationTests`. Verificación web: `npm run typecheck -w @importadora/web-admin` y `npm run build -w @importadora/web-admin`. No inventar `npm test` ni lint.
- Nombres canónicos en inglés `snake_case`; comentarios y textos de UI en español.

## Review Focus

1. **SKU sin fila `MAIN_STORE` (opt-in).** Entregar un pedido de un SKU no controlado debe dejarlo `DELIVERED` sin movimiento ni reserva; un `quantity = 0` en una fila existente sí es "controlado" y debe bloquear con 422 si falta. Test en Task 6.
2. **Límite UTC del día/rango.** Un cobro o entrega de las 21:00 en Bolivia (UTC-4) cae al día UTC siguiente; `paymentsToday`, `deliveredToday` y los rangos deben usar el mismo criterio UTC que Hibernate. Tests en Task 8.
3. **Descuento concurrente de stock.** Dos entregas simultáneas del mismo SKU no deben dejar cantidad negativa; el `UPDATE ... WHERE quantity + delta >= 0` debe decidir, no una lectura previa. Test en Task 4 y verificación E2E en Task 14.
4. **CSV con `;`, `"`, acentos y saltos.** El archivo debe abrir bien en Excel boliviano: BOM, separador `;`, comillas escapadas y `\r\n`. Test en Task 7.
5. **División por cero en cartera.** Límite `0` o sin pagos debe devolver `usagePct`/`daysSinceLastPayment` en `null`, no `Infinity` ni error. Test en Task 9.

---

### Task 1: Migración V7, entidades y contrato de cliente

**Files:**
- Create: `backend-java/src/main/resources/db/migration/V7__admin_stock_reports.sql`
- Create: `backend-java/src/main/java/com/importadora/repuestos/entity/StockEntity.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/entity/InventoryMovementEntity.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/entity/ReservationEntity.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/entity/AppSettingEntity.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/entity/CustomerEntity.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/dto/CustomerRequest.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/dto/CustomerResponse.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/CustomerServiceImpl.java`
- Modify: `shared-types/src/index.ts`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/CustomerServiceImplTest.java`

**Interfaces:**
- Consumes: nada.
- Produces:
  - `StockEntity` con `Long getId()`, `Long getProductId()`, `String getLocationType()`, `Long getDistributorId()`, `int getQuantity()`, `int getMinQuantity()`, `Instant getUpdatedAt()`, `void addQuantity(int delta)`, `void setMinQuantity(int minQuantity)`, factory `static StockEntity of(Long productId, String locationType, Long distributorId, int quantity, int minQuantity)`.
  - `InventoryMovementEntity` con getters de todas las columnas y factory `static InventoryMovementEntity of(Long productId, String locationType, Long distributorId, String movementType, int quantity, Long referenceId, String note)`.
  - `ReservationEntity` con `Long getOrderId()`, `getCustomerId()`, `getProductId()`, `getQuantity()`, `getStatus()`, `getExpiresAt()`, `getCreatedAt()`, y métodos `confirm()`, `fulfill()`, `cancel()`, factory `static ReservationEntity pending(Long orderId, Long customerId, Long productId, int quantity, Instant expiresAt)`.
  - `AppSettingEntity` con `String getKey()`, `String getValue()`, `Instant getUpdatedAt()`, `void changeValue(String value)`, factory `static AppSettingEntity of(String key, String value)`.
  - `CustomerEntity` con `String getZone()`; `create(...)` y `update(...)` reciben `String zone` como segundo parámetro después de `ownerName`.
  - `CustomerRequest` y `CustomerResponse` con `String zone`.
  - `shared-types`: `STOCK_LOCATION_TYPES` (reemplaza `STOCK_LOCATIONS`), `INVENTORY_MOVEMENT_TYPES` (reemplaza `MOVEMENT_TYPES`), `RESERVATION_STATUSES` con `'FULFILLED'`, `CustomerResponse.zone: string | null`.

- [ ] **Step 1: Escribir el test que falla**

En `CustomerServiceImplTest`, agregar:

```java
@Test
void createStoresNullZoneWhenBlank() {
    when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    CustomerResponse created = service.create(new CustomerRequest(
            "Tienda Demo", "  ", "1234567", new BigDecimal("500"),
            "1234", true));

    assertThat(created.zone()).isNull();
}
```

Ajustar el constructor de `CustomerRequest` del test al nuevo orden de campos que define este task.

- [ ] **Step 2: Correr el test y verificar que falla**

Run: `mvn -Dtest=CustomerServiceImplTest#createStoresNullZoneWhenBlank test`
Expected: FAIL de compilación porque `CustomerRequest` aún no tiene `zone`.

- [ ] **Step 3: Escribir V7 y las entidades**

`V7__admin_stock_reports.sql` con el SQL del spec (secciones 3 y 4) **más**:

```sql
ALTER TABLE reservations ADD COLUMN order_id bigint REFERENCES orders(id);
CREATE INDEX reservations_order_idx ON reservations (order_id);
```

El resto del archivo es el del spec, incluyendo el `DROP CONSTRAINT reservations_status_check` y el nuevo `reservations_status_chk`.

Entidades: mapear exactamente las columnas de V1+V7. `ReservationEntity.expiresAt` y `createdAt` son `Instant`; `status` es `String`. `StockEntity.updatedAt` se inicializa en `Instant.now()` y el trigger de V1 lo mantiene en UPDATE.

`CustomerServiceImpl`: `create` y `update` normalizan `zone` con `normalizeOptional` (vacío → `null`), y `toResponse` agrega `customer.getZone()`.

`shared-types`: renombrar las constantes (no hay usos fuera de `shared-types/src/index.ts`), agregar `'FULFILLED'` a `RESERVATION_STATUSES` y `zone: string | null` a `CustomerResponse`.

- [ ] **Step 4: Correr el test y verificar que pasa**

Run: `mvn -Dtest=CustomerServiceImplTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/resources/db/migration/V7__admin_stock_reports.sql backend-java/src/main/java/com/importadora/repuestos/entity backend-java/src/main/java/com/importadora/repuestos/dto/CustomerRequest.java backend-java/src/main/java/com/importadora/repuestos/dto/CustomerResponse.java backend-java/src/main/java/com/importadora/repuestos/service/impl/CustomerServiceImpl.java shared-types/src/index.ts backend-java/src/test/java/com/importadora/repuestos/service/impl/CustomerServiceImplTest.java
git commit -m "feat(stock): V7 y entidades base de stock, reservas y settings"
```

---

### Task 2: Repositorios de stock, movimientos y reservas

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/repository/StockRepository.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/repository/InventoryMovementRepository.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/repository/ReservationRepository.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/repository/AppSettingRepository.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/repository/SupplierReferenceRepository.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/entity/SupplierReferenceEntity.java`
- Modify: `backend-java/src/test/java/com/importadora/repuestos/RepuestosApplicationTests.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/repository/StockRepositoryTest.java` (nuevo, `@DataJpaTest` no: usar mocks no aplica; este task se valida con compilación + smoke de contexto)

**Interfaces:**
- Consumes: entidades de Task 1.
- Produces:
  - `StockRepository`:
    - `Optional<StockEntity> findRow(Long productId, String locationType, Long distributorId)` (JPQL con `coalesce` lógico para `null`).
    - `boolean existsByProductIdAndLocationType(Long productId, String locationType)`.
    - `@Modifying @Query(...) int addQuantity(Long id, int delta, Instant now)`.
    - `Page<StockEntity> search(String q, String locationType, Long distributorId, boolean lowStock, Instant now, Pageable pageable)`.
    - `Page<StockEntity> findByLocationTypeAndDistributorId(String locationType, Long distributorId, Pageable pageable)`.
    - `List<StockEntity> findByProductIdIn(Collection<Long> productIds)`.
  - `InventoryMovementRepository`:
    - `Page<InventoryMovementEntity> findAllByOrderByCreatedAtDesc(Pageable)`.
    - `Page<InventoryMovementEntity> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable)`.
    - `Instant lastEntryAt(Long productId, String locationType, Long distributorId)`.
    - `int sumExitsSince(Long productId, Instant since)`.
  - `ReservationRepository`:
    - `int sumActiveByProduct(Long productId, Instant now)`.
    - `List<ReservationEntity> findByOrderIdAndStatus(Long orderId, String status)`.
    - `List<ReservationEntity> findByOrderIdAndStatusIn(Long orderId, Collection<String> statuses)`.
    - `Page<ReservationEntity> search(String status, Long customerId, Pageable pageable)`.
  - `AppSettingRepository extends JpaRepository<AppSettingEntity, String>`.
  - `SupplierReferenceRepository.findByProductIdInAndIsCurrentTrue(Collection<Long>)`; `SupplierReferenceEntity.getDocumentId()`.

- [ ] **Step 1: Escribir el smoke test que falla**

En `RepuestosApplicationTests`, agregar:

```java
@MockitoBean
private StockRepository stockRepository;
@MockitoBean
private InventoryMovementRepository inventoryMovementRepository;
@MockitoBean
private ReservationRepository reservationRepository;
@MockitoBean
private AppSettingRepository appSettingRepository;
```

Run: `mvn -Dtest=RepuestosApplicationTests test`
Expected: FAIL de compilación porque los repositorios no existen.

- [ ] **Step 2: Implementar los repositorios**

`StockRepository.search` resuelve `q` y `lowStock` en SQL para no traer todo a memoria:

```java
@Query("""
    select s from StockEntity s
    where (:locationType is null or s.locationType = :locationType)
      and (:distributorId is null or s.distributorId = :distributorId)
      and (:q = '' or exists (
            select p.id from MasterProductEntity p
            where p.id = s.productId
              and (lower(p.internalCode) like lower(concat(:q, '%'))
                or lower(p.description) like lower(concat('%', :q, '%'))
                or lower(coalesce(p.brand, '')) like lower(concat('%', :q, '%')))))
      and (:lowStock = false or (s.minQuantity > 0 and
            s.quantity - coalesce((select sum(r.quantity) from ReservationEntity r
                where r.productId = s.productId
                  and (r.status = 'CONFIRMED'
                       or (r.status = 'PENDING' and r.expiresAt > :now))), 0)
            <= s.minQuantity))
    """)
Page<StockEntity> search(...);
```

`addQuantity` usa `set s.quantity = s.quantity + :delta, s.updatedAt = :now where s.id = :id and s.quantity + :delta >= 0`.

`ReservationRepository.sumActiveByProduct` cuenta `CONFIRMED` y `PENDING` con `expiresAt > :now`.

- [ ] **Step 3: Correr el test y verificar que pasa**

Run: `mvn -Dtest=RepuestosApplicationTests test`
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/repository backend-java/src/main/java/com/importadora/repuestos/entity/SupplierReferenceEntity.java backend-java/src/test/java/com/importadora/repuestos/RepuestosApplicationTests.java
git commit -m "feat(stock): repositorios de stock, movimientos y reservas"
```

---

### Task 3: Precios vigentes reutilizables

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/PricingLookup.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/PricingLookupTest.java`

**Interfaces:**
- Consumes: `SupplierReferenceRepository`, `ImportDocumentRepository`.
- Produces:
  - `record PriceInfo(BigDecimal salePriceBs, BigDecimal unitCostBs)`.
  - `PriceInfo forProduct(Long productId)`.
  - `Map<Long, PriceInfo> forProducts(Collection<Long> productIds)`.

- [ ] **Step 1: Escribir el test que falla**

```java
@Test
void bobCostDoesNotUseExchangeRate() {
    // referencia BOB con cost 56.70, tasa 6.96 -> unitCost 56.70
}

@Test
void usdCostMultipliesExchangeRate() {
    // referencia USD con cost 10, tasa 6.96 -> unitCost 69.60
}

@Test
void missingCurrentReferenceReturnsNull() {
    // sin referencia -> Map vacío / null
}
```

Afirmar `unitCostBs` con `compareTo` o `isEqualByComparingTo`.

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=PricingLookupTest test`
Expected: FAIL de compilación.

- [ ] **Step 3: Implementar**

`forProduct` busca la referencia `isCurrent`; si no hay, devuelve `null`. `unitCostBs = costOriginal × (BOB ? 1 : tasaCambioUsdBs)` con escala 4 `HALF_UP`; `salePriceBs` tal cual la referencia. `forProducts` carga referencias y documentos en bloque (`findAllById`) y devuelve un mapa solo con productos que tienen referencia.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=PricingLookupTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/service/impl/PricingLookup.java backend-java/src/test/java/com/importadora/repuestos/service/impl/PricingLookupTest.java
git commit -m "feat(stock): lookup de costo y precio vigente por producto"
```

---

### Task 4: Ajustes de stock y consulta de movimientos

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/StockSummary.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/StockAdjustmentRequest.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/MovementSummary.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/StockService.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/StockServiceImpl.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/controller/StockController.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/StockServiceImplTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/controller/StockControllerTest.java`

**Interfaces:**
- Consumes: repositorios de Task 2, `PricingLookup` de Task 3.
- Produces:
  - `StockSummary(Long stockId, Long productId, String internalCode, String description, String brand, String locationType, Long distributorId, String distributorName, int quantity, int reserved, int available, int minQuantity, boolean lowStock, Integer daysInStock, BigDecimal unitCost, BigDecimal unitPrice)`.
  - `StockAdjustmentRequest(Long productId, String locationType, Long distributorId, Integer quantityDelta, Integer minQuantity, String note)`.
  - `MovementSummary(Long id, Long productId, String internalCode, String locationType, String distributorName, String movementType, int quantity, Long referenceId, String note, Instant createdAt)`.
  - `StockService`:
    - `Page<StockSummary> list(String q, String locationType, Long distributorId, Boolean lowStock, int page, int size)`
    - `Page<StockSummary> listForDistributor(Long userId, int page, int size)`
    - `Page<MovementSummary> movements(Long productId, int page, int size)`
    - `StockSummary adjust(StockAdjustmentRequest request)`

- [ ] **Step 1: Escribir los tests que fallan**

`StockServiceImplTest`:
```java
void negativeDeltaGreaterThanQuantityThrows422()          // addQuantity devuelve 0 -> BusinessRuleException
void positiveAdjustmentOnMissingRowCreatesEntry()          // save + movement ENTRY + note
void regionalDistributorRequiresDistributor()              // 422
void mainStoreRejectsDistributorId()                       // 422
void zeroDeltaThrows422()
void listClampsAvailableAtZero()                           // reserved > quantity -> available 0
void distributorListHasNoPricing()                         // unitCost/unitPrice null
```

`StockControllerTest` (`@WebMvcTest(StockController.class)`):
```java
void distributorCannotAdjustStock()      // 403
void customerCannotListStock()           // 403
void adminAdjustsStock()                 // 201
void invalidLocationTypeReturns400()     // 400
```

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=StockServiceImplTest,StockControllerTest test`
Expected: FAIL de compilación.

- [ ] **Step 3: Implementar**

Reglas de `adjust`:
1. `productId` y `quantityDelta` obligatorios; delta `0` → 422.
2. `locationType` fuera de `MAIN_STORE|REGIONAL_DISTRIBUTOR|IN_TRANSIT` → 400.
3. `REGIONAL_DISTRIBUTOR` sin `distributorId` → 422; cualquier otra ubicación con `distributorId` → 422.
4. `minQuantity < 0` → 422.
5. Buscar fila con `findRow`; si no existe: delta negativo → 422 `"Stock insuficiente"`; si es positivo, crear con cantidad `delta` y `minQuantity` (o `0`).
6. Si existe: `addQuantity(id, delta, now)`; si devuelve `0` → 422; si vino `minQuantity`, `setMinQuantity` y `save`.
7. Movimiento `ENTRY` si delta > 0, `EXIT` si delta < 0, `quantity = abs(delta)`, `note` normalizada (`""` → `null`), `referenceId = null`.
8. Devolver `StockSummary` con `reserved` del producto, `available = max(0, quantity - reserved)`, `lowStock = minQuantity > 0 && available <= minQuantity`, `daysInStock` = días desde `lastEntryAt` si `quantity > 0`, si no `null`.

`list`: normaliza `q`, valida `locationType` (400), `distributorId` sin `REGIONAL_DISTRIBUTOR` → 422, pagina con `PageSupport`; mapea con `PricingLookup`. `listForDistributor`: resuelve el usuario, exige `distributorId`, filtra `REGIONAL_DISTRIBUTOR` y no expone precios. `movements`: orden descendente, `productId` opcional.

Controller: `/api/stock` ADMIN, `/api/stock/me` DISTRIBUTOR, `/api/stock/movements` ADMIN, `/api/stock/adjustments` ADMIN con `201`.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=StockServiceImplTest,StockControllerTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/dto/StockSummary.java backend-java/src/main/java/com/importadora/repuestos/dto/StockAdjustmentRequest.java backend-java/src/main/java/com/importadora/repuestos/dto/MovementSummary.java backend-java/src/main/java/com/importadora/repuestos/service/StockService.java backend-java/src/main/java/com/importadora/repuestos/service/impl/StockServiceImpl.java backend-java/src/main/java/com/importadora/repuestos/controller/StockController.java backend-java/src/test/java/com/importadora/repuestos/service/impl/StockServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/controller/StockControllerTest.java
git commit -m "feat(stock): ajustes atomicos, consulta y movimientos"
```

---

### Task 5: Reservas, TTL y settings

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/ReservationSummary.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/ReservationTtlRequest.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/ReservationTtlResponse.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/ReservationService.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/ReservationServiceImpl.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/SettingService.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/SettingServiceImpl.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/controller/ReservationController.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/controller/AdminSettingController.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/ReservationServiceImplTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/SettingServiceImplTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/controller/ReservationControllerTest.java`

**Interfaces:**
- Consumes: `ReservationRepository`, `AppSettingRepository`, `CustomerRepository`, `MasterProductRepository`.
- Produces:
  - `ReservationSummary(Long id, Long customerId, String customerName, Long productId, String internalCode, String description, int quantity, String status, String effectiveStatus, Instant expiresAt, Instant createdAt)`.
  - `ReservationService.list(String status, Long customerId, int page, int size)`.
  - `SettingService.reservationTtlHours()`, `SettingService.updateReservationTtlHours(int hours)`.
  - `ReservationTtlRequest(Integer hours)`, `ReservationTtlResponse(int reservationTtlHours)`.

- [ ] **Step 1: Escribir los tests que fallan**

```java
// ReservationServiceImplTest
void expiredPendingIsReportedAsExpired()       // PENDING + expiresAt pasado -> effectiveStatus EXPIRED
void confirmedPastExpiryStaysConfirmed()       // CONFIRMED no expira
void invalidStatusThrows422()

// SettingServiceImplTest
void defaultIs72WhenRowMissing()
void rejectsZeroAnd721()
void updatePersistsTextAndReturnsNewValue()
void existingReservationsKeepTheirExpiry()     // verifica que update solo toca app_settings

// ReservationControllerTest
void approverCannotListReservations()          // 403
void adminGetsSettings()                       // 200 {reservationTtlHours:72}
```

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=ReservationServiceImplTest,SettingServiceImplTest,ReservationControllerTest test`
Expected: FAIL de compilación.

- [ ] **Step 3: Implementar**

`ReservationServiceImpl.list`: valida `status` contra `PENDING|CONFIRMED|EXPIRED|CANCELLED|FULFILLED` (422), pagina, resuelve nombres en bloque y calcula `effectiveStatus = PENDING && !expiresAt.isAfter(now) ? "EXPIRED" : status`.

`SettingServiceImpl`: clave `reservation_ttl_hours`; si no existe, `72`. `update`: entero 1–720 (422 fuera de rango), guarda `String.valueOf(hours)` y `updatedAt = Instant.now()`. No toca `reservations`.

Controllers: `GET /api/reservations` ADMIN; `GET /api/admin/settings` ADMIN; `PUT /api/admin/settings/reservation-ttl-hours` ADMIN con body `{hours}`.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=ReservationServiceImplTest,SettingServiceImplTest,ReservationControllerTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/dto/ReservationSummary.java backend-java/src/main/java/com/importadora/repuestos/dto/ReservationTtlRequest.java backend-java/src/main/java/com/importadora/repuestos/dto/ReservationTtlResponse.java backend-java/src/main/java/com/importadora/repuestos/service/ReservationService.java backend-java/src/main/java/com/importadora/repuestos/service/impl/ReservationServiceImpl.java backend-java/src/main/java/com/importadora/repuestos/service/SettingService.java backend-java/src/main/java/com/importadora/repuestos/service/impl/SettingServiceImpl.java backend-java/src/main/java/com/importadora/repuestos/controller/ReservationController.java backend-java/src/main/java/com/importadora/repuestos/controller/AdminSettingController.java backend-java/src/test/java/com/importadora/repuestos/service/impl/ReservationServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/service/impl/SettingServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/controller/ReservationControllerTest.java
git commit -m "feat(stock): reservas, expiracion lazy y TTL configurable"
```

---

### Task 6: Integración de stock y reservas con pedidos y crédito

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/OrderStockSupport.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/OrderServiceImpl.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/CreditRequestServiceImpl.java`
- Modify: `backend-java/src/test/java/com/importadora/repuestos/service/impl/OrderServiceImplTest.java`
- Modify: `backend-java/src/test/java/com/importadora/repuestos/service/impl/CreditRequestServiceImplTest.java`
- Modify: `backend-java/src/test/java/com/importadora/repuestos/RepuestosApplicationTests.java` (si Task 2 ya agregó los mocks, no cambia)

**Interfaces:**
- Consumes: `StockRepository`, `InventoryMovementRepository`, `ReservationRepository`, `SettingService`.
- Produces `OrderStockSupport`:
  - `void reserveForOrder(OrderEntity order, List<OrderLineEntity> lines)`
  - `void confirmReservations(Long orderId)`
  - `void fulfillReservations(Long orderId)`
  - `void cancelReservations(Long orderId)`
  - `void deductForDelivery(OrderEntity order, List<OrderLineEntity> lines)`
  - `void restoreForReturn(OrderEntity order, List<OrderLineEntity> lines)`

- [ ] **Step 1: Escribir los tests que fallan**

`OrderServiceImplTest` (nuevos mocks en el constructor):
```java
void createReservesOnlyControlledProducts()
void confirmMovesPendingReservationsToConfirmed()
void deliverDeductsStockWritesExitAndFulfillsReservation()
void deliverWithoutEnoughStockThrows422AndKeepsOrderConfirmed()
void deliverUncontrolledProductDoesNotMoveStock()
void returnRestoresStockAndWritesReentry()
```

`CreditRequestServiceImplTest`:
```java
void approveConfirmsReservations()
void rejectCancelsReservations()
```

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=OrderServiceImplTest,CreditRequestServiceImplTest test`
Expected: FAIL de compilación por el nuevo constructor/inyecciones.

- [ ] **Step 3: Implementar `OrderStockSupport`**

- `reserveForOrder`: por línea, si `existsByProductIdAndLocationType(productId, "MAIN_STORE")`, guarda `ReservationEntity.pending(order.id, order.customerId, productId, qty, now + ttl horas)`. Nunca bloquea la creación por falta de stock.
- `confirmReservations`: `findByOrderIdAndStatus(orderId, "PENDING")` → `confirm()`.
- `fulfillReservations`: `findByOrderIdAndStatus(orderId, "CONFIRMED")` → `fulfill()`.
- `cancelReservations`: `findByOrderIdAndStatusIn(orderId, List.of("PENDING","CONFIRMED"))` → `cancel()`.
- `deductForDelivery`: por línea controlada, `addQuantity(stockId, -qty, now)`; si `0` → `BusinessRuleException("Stock insuficiente: " + internalCode)`; guarda `EXIT` con `quantity = qty`, `referenceId = order.id`.
- `restoreForReturn`: por línea controlada, `addQuantity(stockId, +qty, now)` y guarda `REENTRY` con `referenceId = order.id`.

`OrderServiceImpl`:
- `create`: guardar las líneas en una lista y, al final, `reserveForOrder(order, savedLines)`.
- `confirm`: después de `order.confirm()`, `confirmReservations(order.getId())`.
- `deliver`: después de `verifyPin`, `deductForDelivery(order, lines)` **antes** de `order.deliver()`; el orden de escritura no importa porque todo es una transacción y el 422 hace rollback.
- `registerReturn`: después de `verifyPin`, `restoreForReturn(order, lines)` antes de `markReturned()`.

`CreditRequestServiceImpl`: `approve` llama `confirmReservations`; `reject` llama `cancelReservations`.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=OrderServiceImplTest,CreditRequestServiceImplTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/service/impl/OrderStockSupport.java backend-java/src/main/java/com/importadora/repuestos/service/impl/OrderServiceImpl.java backend-java/src/main/java/com/importadora/repuestos/service/impl/CreditRequestServiceImpl.java backend-java/src/test/java/com/importadora/repuestos/service/impl/OrderServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/service/impl/CreditRequestServiceImplTest.java
git commit -m "feat(stock): reservas y movimientos integrados al ciclo del pedido"
```

---

### Task 7: CSV y reporte de resumen + ventas

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/util/Csv.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/repository/ReportQueryRepository.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/DashboardSummary.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/SalesReport.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/ReportService.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/ReportServiceImpl.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/util/ReportCsv.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/controller/AdminReportController.java`
- Modify: `backend-java/src/test/java/com/importadora/repuestos/RepuestosApplicationTests.java` (`@MockitoBean JdbcTemplate`)
- Test: `backend-java/src/test/java/com/importadora/repuestos/util/CsvTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/ReportServiceImplTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/controller/AdminReportControllerTest.java`

**Interfaces:**
- Consumes: `JdbcTemplate`, tablas de V1+V7.
- Produces:
  - `Csv.render(List<String> header, List<List<String>> rows) : String` (incluye BOM).
  - `DashboardSummary(Map<String, Long> pendingOrdersByType, AmountCount pendingCredits, AmountCount paymentsToday, AmountCount deliveredToday, BigDecimal receivablesTotalBs, long lowStockCount, QuantityCount staleSamples, long stagingImports)`.
  - `AmountCount(long count, BigDecimal amountBs)`, `QuantityCount(long count, long quantity)` como records anidados en `DashboardSummary`.
  - `SalesReport(SalesTotals totals, List<SalesPeriodRow> rows, List<TopProductRow> topProducts, List<TopCustomerRow> topCustomers, List<ZoneRow> byZone)` con records anidados: `SalesTotals(BigDecimal amountBs, long units, long orders, BigDecimal averageTicketBs, BigDecimal returnsAmountBs, long returnsCount, BigDecimal netAmountBs)`, `SalesPeriodRow(String period, BigDecimal amountBs, long units, long orders)`, `TopProductRow(Long productId, String internalCode, String description, long units, BigDecimal amountBs)`, `TopCustomerRow(Long customerId, String ownerName, String zone, BigDecimal amountBs)`, `ZoneRow(String zone, BigDecimal amountBs, long orders)`.
  - `ReportService`:
    - `DashboardSummary summary()`
    - `SalesReport sales(LocalDate from, LocalDate to, String groupBy, Long customerId, Long productId, String zone)`
  - `ReportQueryRepository.summary(LocalDate today)`, `sales(LocalDate from, LocalDate to, String groupBy, Long customerId, Long productId, String zone)`.
  - `ReportCsv.sales(SalesReport report, LocalDate from, LocalDate to) : CsvFile`; `record CsvFile(String filename, String body)`.
  - Controller `GET /api/admin/reports/summary`, `GET /api/admin/reports/sales`.

- [ ] **Step 1: Escribir los tests que fallan**

```java
// CsvTest
void startsWithBomAndUsesSemicolonAndCrlf()
void escapesQuotesAndSeparators()      // valor `A;B` y `dice "ok"` -> comillas dobles correctas
void nullBecomesEmptyCell()

// ReportServiceImplTest
void defaultRangeIsLast30Days()
void fromAfterToThrows422()
void invalidGroupByThrows422()
void netIsGrossMinusReturns()

// AdminReportControllerTest
void approverCannotSeeReports()                 // 403
void csvSalesHasAttachmentAndBom()              // 200, text/csv, BOM, Content-Disposition
```

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=CsvTest,ReportServiceImplTest,AdminReportControllerTest test`
Expected: FAIL de compilación.

- [ ] **Step 3: Implementar**

`Csv.render`: BOM `\uFEFF`, separador `;`, salto `\r\n`; comillas si el valor contiene `;`, `"`, `\n` o `\r`; `"` interno → `""`.

`ReportServiceImpl`: valida rango (default `to = hoy`, `from = hoy − 29 días`; `from > to` → 422), `groupBy` en `day|week|month` (422), `format` en `json|csv` (422). Delega el SQL a `ReportQueryRepository`.

SQL de ventas (base común):
- `delivered`: `custody_logs.action='DELIVERY'` con `logged_at >= :from AND logged_at < :to + 1 día`, agrupado por pedido, **excluyendo** pedidos con `RETURN` en el mismo rango.
- `returns`: pedidos con `RETURN` en el rango.
- Monto por pedido = `Σ order_lines.line_total_bs`; unidades = `Σ quantity`.
- `groupBy`: `day` → `to_char(date_trunc('day', logged_at),'YYYY-MM-DD')`; `week` → `to_char(date_trunc('week', logged_at),'IYYY-"W"IW')`; `month` → `to_char(date_trunc('month', logged_at),'YYYY-MM')`.
- `averageTicketBs = amountBs / orders` con escala 2; `orders = 0` → `0.00`.
- `topProducts`/`topCustomers` top 10 por monto; `byZone` con `coalesce(customers.zone,'Sin zona')`.
- Filtro `productId` restringe líneas y montos a ese producto; `zone` filtra por `customers.zone`; `customerId` por pedido.

Resumen: implementar los 8 campos de 8.2 con las mismas reglas UTC; `pendingCredits.amountBs` = total de líneas del pedido de cada `credit_requests PENDING`.

`ReportCsv.sales`: encabezado de totales + tabla `period;amountBs;units;orders`; importes con punto decimal y 2 decimales; nombre `ventas-<from>-<to>.csv`.

Controller: `format` default `json`; en CSV responde `ResponseEntity<byte[]>` con `Content-Type: text/csv; charset=UTF-8` y `Content-Disposition: attachment; filename="..."`.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=CsvTest,ReportServiceImplTest,AdminReportControllerTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/util backend-java/src/main/java/com/importadora/repuestos/repository/ReportQueryRepository.java backend-java/src/main/java/com/importadora/repuestos/dto/DashboardSummary.java backend-java/src/main/java/com/importadora/repuestos/dto/SalesReport.java backend-java/src/main/java/com/importadora/repuestos/service/ReportService.java backend-java/src/main/java/com/importadora/repuestos/service/impl/ReportServiceImpl.java backend-java/src/main/java/com/importadora/repuestos/controller/AdminReportController.java backend-java/src/test/java/com/importadora/repuestos/util/CsvTest.java backend-java/src/test/java/com/importadora/repuestos/service/impl/ReportServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/controller/AdminReportControllerTest.java backend-java/src/test/java/com/importadora/repuestos/RepuestosApplicationTests.java
git commit -m "feat(reports): cockpit, ventas y exportador CSV"
```

---

### Task 8: Reportes de cartera, stock, muestras, importaciones y clientes

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/ReceivablesReport.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/StockReport.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/SamplesReport.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/ImportsReport.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/CustomersReport.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/repository/ReportQueryRepository.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/ReportService.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/ReportServiceImpl.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/util/ReportCsv.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/controller/AdminReportController.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/ReportServiceImplTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/controller/AdminReportControllerTest.java`

**Interfaces:**
- Consumes: Task 7.
- Produces:
  - `ReceivablesReport(ReceivablesTotals totals, List<ReceivableRow> rows)`; `ReceivablesTotals(BigDecimal balanceBs, long overLimitCount)`; `ReceivableRow(Long customerId, String ownerName, String phone, String zone, BigDecimal balanceBs, BigDecimal creditLimitBs, BigDecimal usagePct, Instant lastPaymentAt, Integer daysSinceLastPayment)`.
  - `StockReport(StockTotals totals, List<StockReportRow> rows, List<StockAgingRow> aging)`; `StockTotals(long quantity, long reserved, long available, BigDecimal valueCostBs, BigDecimal valueSaleBs, long lowStockCount)`; `StockReportRow` = campos de `StockSummary` + `int sold30`, `int sold90`; `StockAgingRow(String bucket, long products, long quantity)`.
  - `SamplesReport(SamplesTotals totals, List<SampleReportRow> rows, List<SampleCustomerRow> byCustomer)`; `SamplesTotals(long consignedQty, long consignedCount, long soldQty, long soldCount, long returnedQty, long returnedCount, BigDecimal conversionPct, BigDecimal consignedValueBs)`; `SampleReportRow(Long customerId, String ownerName, Long productId, String internalCode, int quantity, String status, Instant deliveredAt, Integer ageDays)`; `SampleCustomerRow(Long customerId, String ownerName, long consignedQty, long soldQty, long returnedQty)`.
  - `ImportsReport(List<ImportReportRow> rows, List<ImportErrorCount> errorCounts, PriceChanges priceChanges, ImportReportRow lastPublished)`; `ImportReportRow(Long documentId, String fileName, String profileName, String status, Instant publishedAt, long rowsTotal, long rowsPublished, long rowsSkipped)`; `ImportErrorCount(String code, long count)`; `PriceChanges(long count, long increased, long decreased)`.
  - `CustomersReport(CustomersTotals totals, List<CustomerReportRow> rows)`; `CustomersTotals(long active, long inactive, long newInRange, long withoutPurchase60)`; `CustomerReportRow(Long customerId, String ownerName, String zone, boolean active, Instant lastOrderAt, long ordersCount, BigDecimal amountBs, BigDecimal balanceBs)`.
  - `ReportService` suma `receivables`, `stock`, `samples`, `imports`, `customers`.
  - `ReportCsv` suma un método por reporte con `CsvFile`.

- [ ] **Step 1: Escribir los tests que fallan**

```java
// ReportServiceImplTest
void receivablesUsageIsNullWhenLimitIsZero()
void receivablesDaysIsNullWhenNoPayments()
void stockAgingBucketsSplitAt30_60_90()
void stockReportDoesNotCountReservedTwice()
void samplesConversionIsZeroWhenNoDecisions()
void importsRowsPublishedIsTotalMinusSkipped()
void customersWithoutPurchase60CountsActiveOnly()

// AdminReportControllerTest
void csvReceivablesHasSemicolonHeader()
void invalidFormatReturns422()
```

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=ReportServiceImplTest,AdminReportControllerTest test`
Expected: FAIL de compilación.

- [ ] **Step 3: Implementar**

- **Cartera:** filas de `customers` (`q` difuso por `owner_name`, exacto por `phone`/`carnet`; `zone` exacta), orden `current_balance DESC`; `usagePct = balance / limit × 100` escala 2, `null` si `limit = 0`; `lastPaymentAt` del último pago `voided = false`; `daysSinceLastPayment` = días entre ese pago y hoy, `null` si no hay. `overLimitCount` = `balance > limit AND limit > 0`.
- **Stock:** reutilizar la lógica de `StockSummary` (misma query de reservas activas); `sold30/sold90` = `Σ inventory_movements.quantity` con `movement_type='EXIT'` por producto en ventanas de 30/90 días; `totals.reserved` suma la reserva **por producto** una sola vez (no por fila) para no duplicar; valorizado omite filas sin precio/costo; `aging` agrupa por `daysInStock` (`0-30`, `31-60`, `61-90`, `+90`), solo filas con cantidad > 0; `zone` filtra por `regional_distributors.zone` y excluye `MAIN_STORE`.
- **Muestras:** `consigned*` = todas las `CONSIGNMENT` vigentes (sin rango); `sold*` = `SOLD` con `delivered_at` en el rango; `returned*` = `RETURNED` con `returned_at` en el rango; `conversionPct = soldCount / (soldCount + returnedCount) × 100`, `0` si el denominador es `0`; `consignedValueBs` = cantidad consignada × `sale_price_bs` vigente; `rows` = muestras con `delivered_at` en el rango (o todas si no hay rango); `ageDays` = días desde `delivered_at` solo para `CONSIGNMENT`, si no `null`.
- **Importaciones:** últimos 50 documentos por `created_at DESC`; `rowsTotal = count(staging_products)`; `rowsSkipped = count(error_codes <> '[]')`; `rowsPublished = rowsTotal − rowsSkipped`; `errorCounts` con `jsonb_array_elements_text(error_codes)` agrupado; `priceChanges` sobre `price_history` de las referencias de esos documentos (`increased` si `new > old`, `decreased` si `new < old`); `lastPublished` = documento `PUBLISHED` más reciente.
- **Clientes:** `active`/`inactive` por `customers.active`; `newInRange` por `created_at` en rango (default últimos 30 días); `withoutPurchase60` = activos sin pedidos en 60 días; `rows` con `lastOrderAt`, `ordersCount` (todos los pedidos), `amountBs` (pedidos `DELIVERY` históricos) y `balanceBs`.

`ReportCsv`: un método por reporte; solo tabla principal + totales; encabezados en español; nombres `cartera-<from>-<to>.csv`, `stock-<from>-<to>.csv`, etc. Para reportes sin rango usar la fecha de hoy en el nombre.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=ReportServiceImplTest,AdminReportControllerTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos/dto backend-java/src/main/java/com/importadora/repuestos/repository/ReportQueryRepository.java backend-java/src/main/java/com/importadora/repuestos/service/ReportService.java backend-java/src/main/java/com/importadora/repuestos/service/impl/ReportServiceImpl.java backend-java/src/main/java/com/importadora/repuestos/util/ReportCsv.java backend-java/src/main/java/com/importadora/repuestos/controller/AdminReportController.java backend-java/src/test/java/com/importadora/repuestos/service/impl/ReportServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/controller/AdminReportControllerTest.java
git commit -m "feat(reports): cartera, stock, muestras, importaciones y clientes"
```

---

### Task 9: Filtros por cliente y ficha 360

**Files:**
- Create: `backend-java/src/main/java/com/importadora/repuestos/dto/CustomerSummaryDetail.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/PaymentSummaryAssembler.java`
- Create: `backend-java/src/main/java/com/importadora/repuestos/service/impl/SampleSummaryAssembler.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/OrderService.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/OrderServiceImpl.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/controller/OrderController.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/PaymentService.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/PaymentServiceImpl.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/controller/AdminPaymentController.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/SampleService.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/SampleServiceImpl.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/controller/SampleController.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/CustomerService.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/service/impl/CustomerServiceImpl.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/controller/AdminCustomerController.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/repository/OrderRepository.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/repository/PaymentRepository.java`
- Modify: `backend-java/src/main/java/com/importadora/repuestos/repository/SampleRepository.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/service/impl/CustomerServiceImplTest.java`
- Test: `backend-java/src/test/java/com/importadora/repuestos/controller/AdminCustomerControllerTest.java`

**Interfaces:**
- Consumes: assemblers de pedidos/cobros/muestras, repositorios existentes.
- Produces:
  - `OrderService.list(Long userId, Long customerId, int page, int size)`.
  - `PaymentService.listAdmin(String q, boolean voided, Long customerId, int page, int size)`.
  - `SampleService.list(Long customerId, int page, int size)`.
  - `CustomerService.summary(Long id) : CustomerSummaryDetail`.
  - `CustomerSummaryDetail(CustomerResponse customer, BigDecimal balanceBs, BigDecimal creditLimitBs, BigDecimal creditUsagePct, Instant lastPaymentAt, Integer daysSinceLastPayment, Instant lastOrderAt, List<OrderSummary> orders, List<PaymentSummary> payments, List<SampleSummary> samples, long openSamples)`.
  - Repositorios: `findTop20By...`, `findTop1By...`, `countByCustomerIdAndStatus`, `findByCustomerIdOrderByCreatedAtDesc`, `findByCustomerIdAndVoidedFalseOrderByPaymentDateDesc`, `findByCustomerIdAndVoidedOrderByPaymentDateDesc`.

- [ ] **Step 1: Escribir los tests que fallan**

```java
// CustomerServiceImplTest
void summaryIncludesBalancesOrdersPaymentsAndSamples()
void summaryUsageIsNullWhenLimitIsZero()
void summaryUnknownCustomerIs404()

// AdminCustomerControllerTest
void approverCannotSeeCustomerSummary()   // 403
void adminGetsCustomerSummary()           // 200 con balanceBs
```

- [ ] **Step 2: Correr y verificar que falla**

Run: `mvn -Dtest=CustomerServiceImplTest,AdminCustomerControllerTest test`
Expected: FAIL de compilación.

- [ ] **Step 3: Implementar**

Filtros: `OrderServiceImpl.list` solo honra `customerId` si el rol es `ADMIN`; en otro caso lo ignora y aplica el alcance actual. `PaymentServiceImpl.listAdmin` agrega `customerId` a la query; `SampleServiceImpl.list` filtra por cliente si viene. Controllers exponen el parámetro opcional.

Assemblers: extraer el mapeo de `PaymentServiceImpl` y `SampleServiceImpl` a componentes reutilizables (mismos DTOs), y usarlos también en la ficha.

`summary`: 404 si el cliente no existe; `creditUsagePct = balance / limit × 100` escala 2, `null` si `limit = 0`; `lastPaymentAt`/`daysSinceLastPayment` del último pago vigente (`null` si no hay); `lastOrderAt` del último pedido; `openSamples = countByCustomerIdAndStatus(id, "CONSIGNMENT")`; las tres listas top 20 con los assemblers.

Controller: `GET /api/admin/customers/{id}/summary` con `@PreAuthorize("hasRole('ADMIN')")`.

- [ ] **Step 4: Correr y verificar que pasa**

Run: `mvn -Dtest=CustomerServiceImplTest,AdminCustomerControllerTest test`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend-java/src/main/java/com/importadora/repuestos backend-java/src/test/java/com/importadora/repuestos/service/impl/CustomerServiceImplTest.java backend-java/src/test/java/com/importadora/repuestos/controller/AdminCustomerControllerTest.java
git commit -m "feat(customers): filtros por cliente y ficha 360"
```

---

### Task 10: Web — formato, modal y confirmación

**Files:**
- Create: `web-admin-ts/src/lib/format.ts`
- Create: `web-admin-ts/src/components/Modal.tsx`
- Create: `web-admin-ts/src/components/ConfirmDialog.tsx`
- Modify: `web-admin-ts/src/views/Payments.tsx`
- Modify: `shared-types/src/index.ts` (si falta algún tipo de label)

**Interfaces:**
- Consumes: `formatBs` de `lib/money.ts`, tipos de `shared-types`.
- Produces:
  - `formatMoney(value: number | null): string`
  - `formatDate(value: string | null): string`
  - `formatDateTime(value: string | null): string`
  - `paymentMethodLabel(method: PaymentMethod): string`
  - `orderTypeLabel(type: OrderType): string`
  - `orderStatusLabel(status: OrderStatus): string`
  - `sampleStatusLabel(status: SampleStatus): string`
  - `locationTypeLabel(location: StockLocation): string`
  - `Modal({ title, children, onClose }: { title: string; children: ReactNode; onClose: () => void })`
  - `ConfirmDialog({ title, message, confirmLabel, onConfirm, onCancel, busy }: {...})`

- [ ] **Step 1: Implementar helpers y componentes**

`formatMoney` delega en `formatBs`; fechas con `Intl.DateTimeFormat('es-BO')` y `'—'` para `null`. `Modal` es un overlay con `role="dialog"`, `aria-modal="true"`, cierre con botón y `Escape`. `ConfirmDialog` reutiliza `Modal` con dos botones.

- [ ] **Step 2: Ajustar `Payments.tsx`**

Reemplazar `{payment.method}` por `paymentMethodLabel(payment.method)`; reemplazar `window.confirm` de `handleVoidPayment` por `ConfirmDialog` (estado `voidTarget: PaymentSummary | null`); usar `formatDateTime` en lugar del `formatDate` local; `SAMPLE_LABELS` pasa a `sampleStatusLabel`.

- [ ] **Step 3: Verificar**

Run: `npm run typecheck -w @importadora/web-admin`
Expected: PASS, sin `window.confirm` en `Payments.tsx` y sin `CASH|QR|TRANSFER` renderizado.

- [ ] **Step 4: Commit**

```bash
git add web-admin-ts/src/lib/format.ts web-admin-ts/src/components/Modal.tsx web-admin-ts/src/components/ConfirmDialog.tsx web-admin-ts/src/views/Payments.tsx
git commit -m "feat(web): formato compartido, modal y confirmacion de anulacion"
```

---

### Task 11: Web — vista de stock

**Files:**
- Create: `web-admin-ts/src/api/stock.ts`
- Create: `web-admin-ts/src/views/Stock.tsx`
- Modify: `web-admin-ts/src/App.tsx`
- Modify: `web-admin-ts/src/lib/modules.ts`

**Interfaces:**
- Consumes: `/api/stock`, `/api/stock/movements`, `/api/stock/adjustments`, `/api/admin/settings*`.
- Produces:
  - `StockSummary`, `MovementSummary` (espejo de los DTOs).
  - `listStock(params)`, `listStockMovements(productId, page, size)`, `adjustStock(input)`, `getSettings()`, `updateReservationTtl(hours)`.
  - Ruta `/stock` y módulo `Stock` solo `ADMIN`.

- [ ] **Step 1: Implementar API y vista**

`Stock.tsx`: filtros (búsqueda, ubicación, solo bajo stock), tabla con producto, ubicación/distribuidor, cantidad, reservado, disponible, mínimo, días en stock, alerta; paginación server-side; modal "Ajustar stock" (delta, mínimo, nota) con validación cliente; modal "Ver movimientos" (lista descendente); campo "Retención de reservas (horas)" con valor vigente, validación 1–720 y guardado.

Estados: carga, vacío ("Sin stock registrado") y error con botón "Reintentar".

- [ ] **Step 2: Registrar ruta y módulo**

`modules.ts`: entrada `{ path: '/stock', to: '/stock', label: 'Stock', roles: ['ADMIN'] }`. `App.tsx`: `<Route path="stock" element={<RequireRole><Stock /></RequireRole>} />`.

- [ ] **Step 3: Verificar**

Run: `npm run typecheck -w @importadora/web-admin`
Expected: PASS.

- [ ] **Step 4: Commit**

```bash
git add web-admin-ts/src/api/stock.ts web-admin-ts/src/views/Stock.tsx web-admin-ts/src/App.tsx web-admin-ts/src/lib/modules.ts
git commit -m "feat(web): vista de stock, ajustes y TTL de reservas"
```

---

### Task 12: Web — vista de reportes

**Files:**
- Create: `web-admin-ts/src/api/reports.ts`
- Create: `web-admin-ts/src/views/Reports.tsx`
- Modify: `web-admin-ts/src/api/client.ts` (descarga CSV autenticada)
- Modify: `web-admin-ts/src/App.tsx`
- Modify: `web-admin-ts/src/lib/modules.ts`

**Interfaces:**
- Consumes: `/api/admin/reports/**`.
- Produces:
  - Tipos espejo de `DashboardSummary`, `SalesReport`, `ReceivablesReport`, `StockReport`, `SamplesReport`, `ImportsReport`, `CustomersReport`.
  - `getReport<T>(path, params)`, `downloadReportCsv(path, params, fallbackName)`.
  - `apiDownload(path): Promise<{ blob: Blob; filename: string | null }>` en `client.ts`.
  - Ruta `/reports`, módulo `Reports` solo `ADMIN`.

- [ ] **Step 1: Implementar `apiDownload`**

Reutiliza el token de `localStorage` y `BASE_URL`; si `response.status === 401` limpia el token; parsea `Content-Disposition` con `filename="..."`; lanza `ApiError` con el problem JSON si falla.

- [ ] **Step 2: Implementar `Reports.tsx`**

Pestañas Ventas, Cartera, Stock, Muestras, Importaciones, Clientes. Barra común: `desde`/`hasta` (default últimos 30 días), zona, botón "Exportar CSV". Cada pestaña: tarjetas de totales + tabla principal; `topProducts`, `topCustomers` y `byZone` solo en pantalla para Ventas. Estados de carga, vacío ("Sin datos en el período") y error con reintento. Fechas en `<input type="date">`; envío de `format=csv` para exportar.

- [ ] **Step 3: Registrar ruta y módulo**

`modules.ts`: `{ path: '/reports', to: '/reports', label: 'Reportes', roles: ['ADMIN'] }`. `App.tsx`: ruta `reports`.

- [ ] **Step 4: Verificar**

Run: `npm run typecheck -w @importadora/web-admin`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add web-admin-ts/src/api/reports.ts web-admin-ts/src/views/Reports.tsx web-admin-ts/src/api/client.ts web-admin-ts/src/App.tsx web-admin-ts/src/lib/modules.ts
git commit -m "feat(web): reportes con filtros y exportacion CSV"
```

---

### Task 13: Web — ficha 360 y cockpit

**Files:**
- Create: `web-admin-ts/src/views/CustomerDetail.tsx`
- Modify: `web-admin-ts/src/api/customers.ts`
- Modify: `web-admin-ts/src/views/Customers.tsx`
- Modify: `web-admin-ts/src/views/Dashboard.tsx`
- Modify: `web-admin-ts/src/App.tsx`
- Modify: `web-admin-ts/src/lib/modules.ts` (solo si hace falta una entrada; `Customers` conserva su ruta)

**Interfaces:**
- Consumes: `GET /api/admin/customers/{id}/summary`, `GET /api/admin/reports/summary`.
- Produces:
  - `getCustomerSummary(id): Promise<CustomerSummaryDetail>`.
  - Ruta `/customers/:id`; enlace "Ver ficha" solo si `currentRole() === 'ADMIN'`.

- [ ] **Step 1: Implementar ficha**

Encabezado: nombre, teléfono, carnet, zona, estado, saldo, límite y uso. Pestañas Pedidos, Cobros, Muestras con las listas del resumen. Botón WhatsApp `https://wa.me/591<telefono>?text=...` deshabilitado si no hay teléfono. Solo lectura.

- [ ] **Step 2: Cockpit en `Dashboard.tsx`**

Para `ADMIN`, cargar `getReport<DashboardSummary>('/api/admin/reports/summary')` y renderizar 8 tarjetas enlazadas: pedidos pendientes por tipo → `/orders`, créditos → `/credits`, cobros de hoy → `/payments`, entregas de hoy → `/reports`, cuentas por cobrar → `/reports`, bajo stock → `/stock?lowStock=true`, muestras > 30 días → `/reports`, importaciones en staging → `/imports/new`. Sin datos: `0`. Mantener las tarjetas de módulos debajo.

- [ ] **Step 3: Enlazar desde `Customers.tsx`**

Agregar en cada fila un `Link` a `/customers/${customer.id}` visible solo para `ADMIN`; no romper el botón "Editar".

- [ ] **Step 4: Verificar**

Run: `npm run typecheck -w @importadora/web-admin`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add web-admin-ts/src/views/CustomerDetail.tsx web-admin-ts/src/api/customers.ts web-admin-ts/src/views/Customers.tsx web-admin-ts/src/views/Dashboard.tsx web-admin-ts/src/App.tsx
git commit -m "feat(web): ficha 360 del cliente y cockpit del panel"
```

---

### Task 14: Cierre — documentación y verificación completa

**Files:**
- Modify: `AGENTS.md` (estado del repo, V7, endpoints y vistas nuevas)
- Modify: `docs/specs/admin-stock-reports.md` solo si el usuario pide registrar el desvío de `reservations.order_id` (no tocar sin pedirlo)

- [ ] **Step 1: Actualizar `AGENTS.md`**

Agregar en §0: V7 aplicada, entidades/repos nuevos, `OrderStockSupport`, reportes y vistas `Stock|Reports|CustomerDetail`. En §0.2: endpoints nuevos y reglas de rol. En §0.1: comandos de verificación usados.

- [ ] **Step 2: Backend completo**

Run: `mvn test`
Expected: PASS, sin PostgreSQL.

Run: `mvn -B -DskipTests compile`
Expected: PASS.

- [ ] **Step 3: Frontend**

Run: `npm run typecheck -w @importadora/web-admin`
Expected: PASS.

Run: `npm run build -w @importadora/web-admin`
Expected: PASS.

Run: `npm run typecheck -w @importadora/mobile-app`
Expected: PASS (sin cambios en móvil).

- [ ] **Step 4: Validación con PostgreSQL real**

Recrear el contenedor/esquema según `AGENTS.md` §0.1 y arrancar el backend; confirmar Flyway V1–V7 y `ddl-auto: validate`.

- [ ] **Step 5: Smoke E2E por API**

Ejecutar la secuencia de §13.5 del spec: ajuste de stock → pedido → confirmar → entregar → devolver; verificar `stock`, `inventory_movements`, `reservations`, `/api/admin/reports/summary`, `/api/admin/reports/sales` y `format=csv`.

- [ ] **Step 6: Commit final**

```bash
git add AGENTS.md
git commit -m "docs: estado del repo tras stock, reservas y reportes"
```

---

## Self-Review

- **Cobertura del spec:** V7 (Task 1), stock/ajustes/movimientos (Tasks 2–4), reservas/TTL (Tasks 5–6), integración con pedidos y crédito (Task 6), API de filtros y ficha 360 (Task 9), reportes y CSV (Tasks 7–8), UI completa (Tasks 10–13), verificación y `AGENTS.md` (Task 14). Los criterios de aceptación 1–18 quedan cubiertos por tests unitarios/`@WebMvcTest`, `typecheck`/`build` y el smoke E2E.
- **Consistencia de tipos:** `StockSummary` se define una vez y `StockReportRow` lo extiende con `sold30/sold90`; `CustomerSummaryDetail` usa `CustomerResponse`, `OrderSummary`, `PaymentSummary` y `SampleSummary` existentes; los nombres de repositorios y métodos coinciden entre tasks.
- **Review Focus con test:** opt-in (Task 6), UTC (Task 8), concurrencia (Task 4/6), CSV (Task 7), división por cero (Task 9).
- **Desvíos declarados:** `reservations.order_id` y `SAMPLE` reservando/descontando, ambos aprobados por el usuario. `SOLD` de muestras se fecha por `delivered_at` porque el esquema no tiene `sold_at` (se documenta en el plan, no se inventa columna).

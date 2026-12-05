package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.MovementSummary;
import com.importadora.repuestos.dto.StockAdjustmentRequest;
import com.importadora.repuestos.dto.StockSummary;
import com.importadora.repuestos.entity.InventoryMovementEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.StockEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.InventoryMovementRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.repository.StockRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.StockService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Existencias por ubicacion, ajustes atomicos y bitacora de movimientos
 * (spec 4.3-4.5). El precio y costo salen de `PricingLookup`; el DISTRIBUTOR
 * nunca los recibe.
 */
@Service
public class StockServiceImpl implements StockService {

    private static final String REGIONAL_DISTRIBUTOR = "REGIONAL_DISTRIBUTOR";
    private static final Set<String> LOCATION_TYPES =
            Set.of("MAIN_STORE", REGIONAL_DISTRIBUTOR, "IN_TRANSIT");

    private final StockRepository stock;
    private final InventoryMovementRepository movements;
    private final ReservationRepository reservations;
    private final MasterProductRepository products;
    private final RegionalDistributorRepository distributors;
    private final UserRepository users;
    private final PricingLookup pricing;

    public StockServiceImpl(
            StockRepository stock,
            InventoryMovementRepository movements,
            ReservationRepository reservations,
            MasterProductRepository products,
            RegionalDistributorRepository distributors,
            UserRepository users,
            PricingLookup pricing) {
        this.stock = stock;
        this.movements = movements;
        this.reservations = reservations;
        this.products = products;
        this.distributors = distributors;
        this.users = users;
        this.pricing = pricing;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockSummary> list(
            String q, String locationType, Long distributorId, Boolean lowStock, int page, int size) {
        String location = normalizeLocationFilter(locationType);
        if (distributorId != null && !REGIONAL_DISTRIBUTOR.equals(location)) {
            throw new BusinessRuleException("distributorId solo aplica a REGIONAL_DISTRIBUTOR");
        }
        PageRequest pageable = PageSupport.pageable(page, size);
        Instant now = Instant.now();
        // El repositorio usa `(:q = '')`; `null` o blanco deben llegar como "".
        String term = StringUtils.hasText(q) ? q.trim() : "";
        Page<StockEntity> found = stock.search(
                term, location, distributorId, Boolean.TRUE.equals(lowStock), now, pageable);
        return mapPage(found, now, true);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StockSummary> listForDistributor(Long userId, int page, int size) {
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        if (user.getDistributorId() == null) {
            throw new BusinessRuleException("El usuario no tiene distribuidor asociado");
        }
        PageRequest pageable = PageSupport.pageable(page, size);
        Instant now = Instant.now();
        Page<StockEntity> found = stock.search(
                "", REGIONAL_DISTRIBUTOR, user.getDistributorId(), false, now, pageable);
        return mapPage(found, now, false);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MovementSummary> movements(Long productId, int page, int size) {
        PageRequest pageable = PageSupport.pageable(page, size);
        Page<InventoryMovementEntity> found = productId == null
                ? movements.findAllByOrderByCreatedAtDesc(pageable)
                : movements.findByProductIdOrderByCreatedAtDesc(productId, pageable);

        List<Long> productIds = found.getContent().stream()
                .map(InventoryMovementEntity::getProductId)
                .distinct()
                .toList();
        Map<Long, MasterProductEntity> productsById = productsById(productIds);
        Map<Long, String> distributorNames = distributorNames(found.getContent().stream()
                .map(InventoryMovementEntity::getDistributorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());

        return found.map(movement -> new MovementSummary(
                movement.getId(),
                movement.getProductId(),
                internalCode(productsById.get(movement.getProductId())),
                movement.getLocationType(),
                movement.getDistributorId() == null
                        ? null
                        : distributorNames.get(movement.getDistributorId()),
                movement.getMovementType(),
                movement.getQuantity(),
                movement.getReferenceId(),
                movement.getNote(),
                movement.getCreatedAt()));
    }

    @Override
    @Transactional
    public StockSummary adjust(StockAdjustmentRequest request) {
        Long productId = request.productId();
        Integer deltaValue = request.quantityDelta();
        if (productId == null) {
            throw new BusinessRuleException("productId es obligatorio");
        }
        if (deltaValue == null) {
            throw new BusinessRuleException("quantityDelta es obligatorio");
        }
        int delta = deltaValue;
        if (delta == 0) {
            throw new BusinessRuleException("El delta no puede ser 0");
        }

        String locationType = requireLocationType(request.locationType());
        Long distributorId = request.distributorId();
        if (REGIONAL_DISTRIBUTOR.equals(locationType)) {
            if (distributorId == null) {
                throw new BusinessRuleException("REGIONAL_DISTRIBUTOR exige distributorId");
            }
        } else if (distributorId != null) {
            throw new BusinessRuleException("distributorId solo aplica a REGIONAL_DISTRIBUTOR");
        }

        Integer requestedMin = request.minQuantity();
        if (requestedMin != null && requestedMin < 0) {
            throw new BusinessRuleException("minQuantity no puede ser negativo");
        }

        Instant now = Instant.now();
        Optional<StockEntity> existing =
                stock.findRow(productId, locationType, distributorId);

        StockEntity row;
        int quantity;
        int minQuantity;
        if (existing.isEmpty()) {
            if (delta < 0) {
                throw new BusinessRuleException("Stock insuficiente");
            }
            minQuantity = requestedMin == null ? 0 : requestedMin;
            row = stock.save(StockEntity.of(
                    productId, locationType, distributorId, delta, minQuantity));
            quantity = delta;
        } else {
            row = existing.get();
            quantity = row.getQuantity() + delta;
            minQuantity = requestedMin == null ? row.getMinQuantity() : requestedMin;
            int updated = stock.addQuantity(row.getId(), delta, now);
            if (updated == 0) {
                throw new BusinessRuleException("Stock insuficiente");
            }
            if (requestedMin != null) {
                // `minQuantity` se escribe con un UPDATE propio: `quantity` solo la
                // mueve `addQuantity`. Nunca tocar `row` para no pisar incrementos
                // concurrentes ni provocar un flush con cantidad vieja.
                stock.updateMinQuantity(row.getId(), minQuantity, now);
            }
            quantity = stock.findQuantityById(row.getId()).orElse(quantity);
        }

        String note = StringUtils.hasText(request.note()) ? request.note().trim() : null;
        movements.save(InventoryMovementEntity.of(
                productId,
                locationType,
                distributorId,
                delta > 0 ? "ENTRY" : "EXIT",
                Math.abs(delta),
                null,
                note));

        String distributorName = distributorId == null
                ? null
                : distributorNames(List.of(distributorId)).get(distributorId);
        return toSummary(
                row,
                products.findById(productId).orElse(null),
                distributorName,
                quantity,
                minQuantity,
                pricing.forProduct(productId),
                now);
    }

    private Page<StockSummary> mapPage(Page<StockEntity> found, Instant now, boolean includePricing) {
        List<Long> productIds = found.getContent().stream()
                .map(StockEntity::getProductId)
                .distinct()
                .toList();
        Map<Long, MasterProductEntity> productsById = productsById(productIds);
        Map<Long, String> distributorNames = distributorNames(found.getContent().stream()
                .map(StockEntity::getDistributorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        Map<Long, PricingLookup.PriceInfo> prices = includePricing && !productIds.isEmpty()
                ? pricing.forProducts(productIds)
                : Map.of();

        return found.map(row -> toSummary(
                row,
                productsById.get(row.getProductId()),
                row.getDistributorId() == null
                        ? null
                        : distributorNames.get(row.getDistributorId()),
                row.getQuantity(),
                row.getMinQuantity(),
                prices.get(row.getProductId()),
                now));
    }

    private StockSummary toSummary(
            StockEntity row,
            MasterProductEntity product,
            String distributorName,
            int quantity,
            int minQuantity,
            PricingLookup.PriceInfo price,
            Instant now) {
        int reserved = reservations.sumActiveByProduct(row.getProductId(), now);
        int available = Math.max(0, quantity - reserved);
        boolean lowStock = minQuantity > 0 && available <= minQuantity;
        Integer daysInStock = quantity > 0 ? daysSinceLastEntry(row, now) : null;
        return new StockSummary(
                row.getId(),
                row.getProductId(),
                internalCode(product),
                product == null ? null : product.getDescription(),
                product == null ? null : product.getBrand(),
                row.getLocationType(),
                row.getDistributorId(),
                distributorName,
                quantity,
                reserved,
                available,
                minQuantity,
                lowStock,
                daysInStock,
                price == null ? null : price.unitCostBs(),
                price == null ? null : price.salePriceBs());
    }

    private Integer daysSinceLastEntry(StockEntity row, Instant now) {
        Instant lastEntry = movements.lastEntryAt(
                row.getProductId(), row.getLocationType(), row.getDistributorId());
        return lastEntry == null ? null : (int) ChronoUnit.DAYS.between(lastEntry, now);
    }

    private Map<Long, MasterProductEntity> productsById(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        return products.findAllById(productIds).stream()
                .collect(Collectors.toMap(MasterProductEntity::getId, Function.identity()));
    }

    private Map<Long, String> distributorNames(Collection<Long> distributorIds) {
        if (distributorIds.isEmpty()) {
            return Map.of();
        }
        return distributors.findAllById(distributorIds).stream()
                .collect(Collectors.toMap(
                        RegionalDistributorEntity::getId, RegionalDistributorEntity::getName));
    }

    private static String internalCode(MasterProductEntity product) {
        return product == null ? null : product.getInternalCode();
    }

    /** `null`/blanco no filtra; cualquier otro valor debe ser una ubicacion valida. */
    private static String normalizeLocationFilter(String locationType) {
        return StringUtils.hasText(locationType) ? requireLocationType(locationType) : null;
    }

    private static String requireLocationType(String locationType) {
        if (!StringUtils.hasText(locationType)) {
            throw new BadRequestException("locationType invalido");
        }
        String normalized = locationType.trim().toUpperCase(Locale.ROOT);
        if (!LOCATION_TYPES.contains(normalized)) {
            throw new BadRequestException("locationType invalido: " + locationType);
        }
        return normalized;
    }
}

package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.MasterProductAdminResponse;
import com.importadora.repuestos.dto.MasterProductRequest;
import com.importadora.repuestos.dto.MasterProductResponse;
import com.importadora.repuestos.dto.ProductSummary;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.service.ProductService;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ProductServiceImpl implements ProductService {

    private static final String ADMIN = "ADMIN";
    private static final String APPROVER = "APPROVER";

    private final MasterProductRepository products;
    private final SupplierReferenceRepository references;

    public ProductServiceImpl(
            MasterProductRepository products,
            SupplierReferenceRepository references) {
        this.products = products;
        this.references = references;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductSummary> search(String query, int page, int size) {
        PageRequest pageable = PageSupport.pageable(page, size);
        Page<MasterProductEntity> found = products.search(normalizeQuery(query), pageable);
        List<Long> ids = found.getContent().stream().map(MasterProductEntity::getId).toList();

        Map<Long, BigDecimal> prices = ids.isEmpty()
                ? Map.of()
                : references.findCurrentPrices(ids).stream()
                        .collect(Collectors.toMap(
                                row -> ((Number) row[0]).longValue(),
                                row -> (BigDecimal) row[1]));

        return found.map(product -> new ProductSummary(
                product.getId(),
                product.getInternalCode(),
                product.getDescription(),
                product.getBrand(),
                product.getCompatibleVehicle(),
                product.getReferenceOem(),
                prices.get(product.getId())));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<?> listForRole(
            String role, Boolean active, String query, int page, int size) {
        boolean admin = ADMIN.equals(role);
        if (!admin && !APPROVER.equals(role)) {
            throw new AccessDeniedException("Rol sin acceso a productos maestros");
        }
        if (!admin && Boolean.FALSE.equals(active)) {
            throw new AccessDeniedException("Solo ADMIN puede listar productos inactivos");
        }

        boolean filter = PageSupport.filterDefault(active);
        PageRequest pageable = PageSupport.pageable(page, size);
        Page<MasterProductEntity> found = products.searchAdmin(normalizeQuery(query), filter, pageable);

        if (!admin) {
            return found.map(this::toPlainResponse);
        }

        Map<Long, PriceRow> prices = pricesFor(found.getContent());
        return found.map(product -> toAdminResponse(product, prices.get(product.getId())));
    }

    @Override
    @Transactional
    public MasterProductAdminResponse create(MasterProductRequest request) {
        String internalCode = request.internalCode().trim();
        if (products.existsByInternalCode(internalCode)) {
            throw new ConflictException("Ya existe un producto con ese internalCode");
        }
        MasterProductEntity product = new MasterProductEntity(
                internalCode,
                request.description().trim(),
                normalizeOptional(request.brand()),
                normalizeOptional(request.compatibleVehicle()),
                normalizeOptional(request.referenceOem()));
        product.update(
                product.getDescription(),
                product.getBrand(),
                product.getCompatibleVehicle(),
                product.getReferenceOem(),
                request.active() == null || request.active());

        MasterProductEntity saved = products.save(product);
        Map<Long, PriceRow> prices = pricesFor(List.of(saved));
        return toAdminResponse(saved, prices.get(saved.getId()));
    }

    @Override
    @Transactional
    public MasterProductAdminResponse update(Long id, MasterProductRequest request) {
        MasterProductEntity product = products.findById(id)
                .orElseThrow(() -> new NotFoundException("Producto no encontrado"));

        if (!product.getInternalCode().equals(request.internalCode().trim())) {
            throw new BusinessRuleException("internalCode es inmutable y no puede cambiarse");
        }

        product.update(
                request.description().trim(),
                normalizeOptional(request.brand()),
                normalizeOptional(request.compatibleVehicle()),
                normalizeOptional(request.referenceOem()),
                request.active() == null ? product.isActive() : request.active());

        MasterProductEntity saved = products.save(product);
        Map<Long, PriceRow> prices = pricesFor(List.of(saved));
        return toAdminResponse(saved, prices.get(saved.getId()));
    }

    /**
     * Precios de la `supplier_reference` del `import_document` PUBLISHED mas
     * reciente. Filas: [productId, cost_original, cost_currency, sale_price_bs,
     * tasa_cambio_usd_bs].
     */
    private Map<Long, PriceRow> pricesFor(Collection<MasterProductEntity> found) {
        List<Long> ids = found.stream().map(MasterProductEntity::getId).toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return references.findLatestPublishedPrices(ids).stream()
                .collect(Collectors.toMap(
                        row -> ((Number) row[0]).longValue(),
                        row -> new PriceRow(
                                (BigDecimal) row[1],
                                (BigDecimal) row[3],
                                (BigDecimal) row[4])));
    }

    private MasterProductResponse toPlainResponse(MasterProductEntity product) {
        return new MasterProductResponse(
                product.getId(),
                product.getInternalCode(),
                product.getDescription(),
                product.getBrand(),
                product.getCompatibleVehicle(),
                product.getReferenceOem(),
                product.isActive());
    }

    private MasterProductAdminResponse toAdminResponse(
            MasterProductEntity product, PriceRow price) {
        return new MasterProductAdminResponse(
                product.getId(),
                product.getInternalCode(),
                product.getDescription(),
                product.getBrand(),
                product.getCompatibleVehicle(),
                product.getReferenceOem(),
                product.isActive(),
                price == null ? null : price.costOriginal(),
                price == null ? null : price.tasaCambioUsdBs(),
                price == null ? null : price.salePriceBs());
    }

    private static String normalizeQuery(String query) {
        return StringUtils.hasText(query) ? query.trim() : "";
    }

    private static String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /** @param costOriginal monto tal como viene en el archivo (USD o BOB). */
    private record PriceRow(
            BigDecimal costOriginal,
            BigDecimal salePriceBs,
            BigDecimal tasaCambioUsdBs) {
    }
}

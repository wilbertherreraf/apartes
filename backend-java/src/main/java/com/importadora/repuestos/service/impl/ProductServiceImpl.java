package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.ProductSummary;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.service.ProductService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ProductServiceImpl implements ProductService {

    private static final int MAX_PAGE_SIZE = 100;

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
        String term = StringUtils.hasText(query) ? query.trim() : "";
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0),
                Math.clamp(size, 1, MAX_PAGE_SIZE));

        Page<MasterProductEntity> found = products.search(term, pageable);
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
}

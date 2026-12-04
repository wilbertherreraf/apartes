package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.entity.ImportDocumentEntity;
import com.importadora.repuestos.entity.SupplierReferenceEntity;
import com.importadora.repuestos.repository.ImportDocumentRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import com.importadora.repuestos.service.PriceCalculator;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Precio de venta vigente y costo unitario en Bs de un producto.
 * El costo usa la moneda de la referencia (cost_currency) y, si es USD, la tasa del
 * import_document (tasa_cambio_usd_bs). El precio de venta se toma ya persistido.
 */
@Component
public class PricingLookup {

    public record PriceInfo(BigDecimal salePriceBs, BigDecimal unitCostBs) {
    }

    private final SupplierReferenceRepository references;
    private final ImportDocumentRepository documents;

    public PricingLookup(
            SupplierReferenceRepository references, ImportDocumentRepository documents) {
        this.references = references;
        this.documents = documents;
    }

    /** Null cuando el producto no tiene referencia vigente. */
    public PriceInfo forProduct(Long productId) {
        return references.findByProductIdAndIsCurrentTrue(productId)
                .map(reference -> {
                    ImportDocumentEntity document = documents.findById(reference.getDocumentId())
                            .orElseThrow(() -> new IllegalStateException(
                                    "Referencia vigente sin import_document: "
                                            + reference.getDocumentId()));
                    return toPriceInfo(reference, document);
                })
                .orElse(null);
    }

    /** Solo incluye productos con referencia vigente. */
    public Map<Long, PriceInfo> forProducts(Collection<Long> productIds) {
        if (productIds.isEmpty()) {
            return Map.of();
        }
        List<SupplierReferenceEntity> current =
                references.findByProductIdInAndIsCurrentTrue(productIds);
        if (current.isEmpty()) {
            return Map.of();
        }
        Set<Long> documentIds = current.stream()
                .map(SupplierReferenceEntity::getDocumentId)
                .collect(Collectors.toSet());
        Map<Long, ImportDocumentEntity> documentsById = documents.findAllById(documentIds).stream()
                .collect(Collectors.toMap(ImportDocumentEntity::getId, Function.identity()));
        Map<Long, PriceInfo> prices = new HashMap<>();
        for (SupplierReferenceEntity reference : current) {
            ImportDocumentEntity document = documentsById.get(reference.getDocumentId());
            if (document == null) {
                throw new IllegalStateException(
                        "Referencia vigente sin import_document: " + reference.getDocumentId());
            }
            prices.put(reference.getProductId(), toPriceInfo(reference, document));
        }
        return prices;
    }

    private PriceInfo toPriceInfo(SupplierReferenceEntity reference, ImportDocumentEntity document) {
        BigDecimal unitCostBs = PriceCalculator.BOB.equalsIgnoreCase(reference.getCostCurrency())
                ? reference.getCostOriginal()
                : reference.getCostOriginal().multiply(document.getTasaCambioUsdBs());
        return new PriceInfo(
                reference.getSalePriceBs(),
                unitCostBs.setScale(4, RoundingMode.HALF_UP));
    }
}

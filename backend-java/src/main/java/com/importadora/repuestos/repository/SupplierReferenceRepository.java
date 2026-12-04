package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.SupplierReferenceEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierReferenceRepository extends JpaRepository<SupplierReferenceEntity, Long> {

    Optional<SupplierReferenceEntity> findByProductIdAndIsCurrentTrue(Long productId);

    List<SupplierReferenceEntity> findByProductIdInAndIsCurrentTrue(Collection<Long> productIds);

    @Query("""
            select sr.productId, sr.salePriceBs
            from SupplierReferenceEntity sr
            where sr.isCurrent = true and sr.productId in :productIds
            """)
    List<Object[]> findCurrentPrices(@Param("productIds") Collection<Long> productIds);

    /**
     * Referencia del `import_document` PUBLISHED mas reciente por producto.
     * Desempate: published_at DESC, document id DESC, reference id DESC.
     * Filas: [productId, cost_original, cost_currency, sale_price_bs, tasa_cambio_usd_bs].
     */
    @Query(value = """
            select distinct on (r.product_id)
                   r.product_id,
                   r.cost_original,
                   r.cost_currency,
                   r.sale_price_bs,
                   d.tasa_cambio_usd_bs
            from supplier_references r
            join import_documents d on d.id = r.document_id
            where r.product_id in (:productIds) and d.status = 'PUBLISHED'
            order by r.product_id, d.published_at desc nulls last, d.id desc, r.id desc
            """, nativeQuery = true)
    List<Object[]> findLatestPublishedPrices(@Param("productIds") Collection<Long> productIds);
}

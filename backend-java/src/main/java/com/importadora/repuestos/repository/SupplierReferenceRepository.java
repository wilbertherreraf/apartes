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

    @Query("""
            select sr.productId, sr.salePriceBs
            from SupplierReferenceEntity sr
            where sr.isCurrent = true and sr.productId in :productIds
            """)
    List<Object[]> findCurrentPrices(@Param("productIds") Collection<Long> productIds);
}

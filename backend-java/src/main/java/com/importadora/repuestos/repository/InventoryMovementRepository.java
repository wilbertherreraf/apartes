package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.InventoryMovementEntity;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovementEntity, Long> {

    Page<InventoryMovementEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<InventoryMovementEntity> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable pageable);

    /**
     * Ultima entrada del producto en la ubicacion exacta. `distributorId` nulo
     * exige movimientos sin distribuidor; devuelve null si nunca hubo entrada.
     */
    @Query("""
            select max(m.createdAt) from InventoryMovementEntity m
            where m.productId = :productId
              and m.locationType = :locationType
              and m.movementType = 'ENTRY'
              and ((:distributorId is null and m.distributorId is null)
                   or m.distributorId = :distributorId)
            """)
    Instant lastEntryAt(
            @Param("productId") Long productId,
            @Param("locationType") String locationType,
            @Param("distributorId") Long distributorId);

    /** Unidades despachadas (EXIT) del producto desde `since`, para reportes. */
    @Query("""
            select coalesce(sum(m.quantity), 0) from InventoryMovementEntity m
            where m.productId = :productId
              and m.movementType = 'EXIT'
              and m.createdAt >= :since
            """)
    int sumExitsSince(@Param("productId") Long productId, @Param("since") Instant since);
}

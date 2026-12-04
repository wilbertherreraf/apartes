package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.ReservationEntity;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<ReservationEntity, Long> {

    /** Reservas que descuentan disponibilidad: CONFIRMED o PENDING vigente. */
    @Query("""
            select coalesce(sum(r.quantity), 0) from ReservationEntity r
            where r.productId = :productId
              and (r.status = 'CONFIRMED'
                   or (r.status = 'PENDING' and r.expiresAt > :now))
            """)
    int sumActiveByProduct(@Param("productId") Long productId, @Param("now") Instant now);

    List<ReservationEntity> findByOrderIdAndStatus(Long orderId, String status);

    List<ReservationEntity> findByOrderIdAndStatusIn(Long orderId, Collection<String> statuses);

    /**
     * Listado del panel. `EXPIRED` no se persiste: se filtra como PENDING con
     * `expires_at` vencido. `null`/blanco no filtra por estado.
     */
    @Query("""
            select r from ReservationEntity r
            where (:status is null or :status = ''
                   or (:status = 'EXPIRED' and r.status = 'PENDING' and r.expiresAt <= current_timestamp)
                   or (r.status = :status and :status <> 'EXPIRED'))
              and (:customerId is null or r.customerId = :customerId)
            order by r.createdAt desc
            """)
    Page<ReservationEntity> search(
            @Param("status") String status,
            @Param("customerId") Long customerId,
            Pageable pageable);
}

package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.PaymentEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    Page<PaymentEntity> findAllByOrderByPaymentDateDesc(Pageable pageable);

    /**
     * Cobros de la zona del distribuidor: los que cobró él mismo o los que
     * corresponden a pedidos que el ADMIN le asignó.
     */
    @Query("""
            select p from PaymentEntity p
            where p.receivedByDistributorId = :distributorId
               or p.orderId in (
                   select o.id from OrderEntity o where o.distributorId = :distributorId)
            order by p.paymentDate desc
            """)
    Page<PaymentEntity> findForDistributor(
            @Param("distributorId") Long distributorId, Pageable pageable);
}

package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.PaymentEntity;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<PaymentEntity, Long> {

    Page<PaymentEntity> findByVoidedOrderByPaymentDateDesc(boolean voided, Pageable pageable);

    Page<PaymentEntity> findByCustomerIdAndVoidedOrderByPaymentDateDesc(
            Long customerId, boolean voided, Pageable pageable);

    /** El DISTRIBUTOR solo ve los cobros que recibio el mismo (spec 3.1). */
    Page<PaymentEntity> findByReceivedByDistributorIdAndVoidedOrderByPaymentDateDesc(
            Long distributorId, boolean voided, Pageable pageable);

    /** Listado del ABM: `reference` por prefijo; `voided` lo controla el servicio. */
    @Query("""
            select p from PaymentEntity p
            where p.voided = :voided
              and (:customerId is null or p.customerId = :customerId)
              and (:q = '' or lower(coalesce(p.reference, '')) like lower(concat(:q, '%')))
            order by p.paymentDate desc
            """)
    Page<PaymentEntity> searchAdmin(
            @Param("q") String q,
            @Param("voided") boolean voided,
            @Param("customerId") Long customerId,
            Pageable pageable);

    List<PaymentEntity> findTop20ByCustomerIdAndVoidedFalseOrderByPaymentDateDesc(
            Long customerId);

    Optional<PaymentEntity> findTop1ByCustomerIdAndVoidedFalseOrderByPaymentDateDesc(
            Long customerId);

    /** Suma vigente para recalcular `customers.current_balance`. */
    @Query("""
            select coalesce(sum(p.amountBs), 0)
            from PaymentEntity p
            where p.customerId = :customerId and p.voided = false
            """)
    BigDecimal sumActiveByCustomer(@Param("customerId") Long customerId);
}

package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.CreditRequestEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditRequestRepository extends JpaRepository<CreditRequestEntity, Long> {

    Page<CreditRequestEntity> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);

    Page<CreditRequestEntity> findAllByOrderByCreatedAtAsc(Pageable pageable);

    Optional<CreditRequestEntity> findByOrderId(Long orderId);
}

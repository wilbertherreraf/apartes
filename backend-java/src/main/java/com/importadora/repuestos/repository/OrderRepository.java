package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.OrderEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<OrderEntity, Long> {

    Optional<OrderEntity> findByClientUuid(UUID clientUuid);

    Page<OrderEntity> findByCustomerIdOrderByCreatedAtDesc(Long customerId, Pageable pageable);

    List<OrderEntity> findTop20ByCustomerIdOrderByCreatedAtDesc(Long customerId);

    Optional<OrderEntity> findTop1ByCustomerIdOrderByCreatedAtDesc(Long customerId);

    Page<OrderEntity> findByDistributorIdOrderByCreatedAtDesc(Long distributorId, Pageable pageable);

    Page<OrderEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

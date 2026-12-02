package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.CustomerEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<CustomerEntity, Long> {

    Page<CustomerEntity> findByActiveTrueOrderByNameAsc(Pageable pageable);

    Page<CustomerEntity> findByNameContainingIgnoreCaseAndActiveTrueOrderByNameAsc(
            String name, Pageable pageable);
}

package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.ExternalSupplierEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExternalSupplierRepository extends JpaRepository<ExternalSupplierEntity, Long> {

    Optional<ExternalSupplierEntity> findFirstByActiveTrueOrderByIdAsc();
}

package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.ExternalSupplierEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExternalSupplierRepository extends JpaRepository<ExternalSupplierEntity, Long> {

    Optional<ExternalSupplierEntity> findFirstByActiveTrueOrderByIdAsc();

    @Query("""
            select s from ExternalSupplierEntity s
            where s.active = :active
              and (:q = '' or lower(s.name) like lower(concat('%', :q, '%')))
            order by s.name asc
            """)
    Page<ExternalSupplierEntity> searchAdmin(
            @Param("q") String q,
            @Param("active") boolean active,
            Pageable pageable);
}

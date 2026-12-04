package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.MasterProductEntity;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MasterProductRepository extends JpaRepository<MasterProductEntity, Long> {

    Optional<MasterProductEntity> findByInternalCode(String internalCode);

    boolean existsByInternalCode(String internalCode);

    Optional<MasterProductEntity> findByBrandIgnoreCaseAndReferenceOemIgnoreCase(
            String brand, String referenceOem);

    /** Catalogo de venta: solo productos activos. */
    @Query("""
            select p from MasterProductEntity p
            where p.active = true
              and (lower(p.description) like lower(concat('%', :q, '%'))
               or lower(p.internalCode) like lower(concat('%', :q, '%'))
               or lower(coalesce(p.brand, '')) like lower(concat('%', :q, '%'))
               or lower(coalesce(p.referenceOem, '')) like lower(concat('%', :q, '%'))
               or lower(coalesce(p.compatibleVehicle, '')) like lower(concat('%', :q, '%')))
            order by p.description
            """)
    Page<MasterProductEntity> search(@Param("q") String q, Pageable pageable);

    /** Listado del ABM: mismos filtros mas el estado `active`. */
    @Query("""
            select p from MasterProductEntity p
            where p.active = :active
              and (:q = ''
               or lower(p.internalCode) like lower(concat(:q, '%'))
               or lower(p.description) like lower(concat('%', :q, '%'))
               or lower(coalesce(p.brand, '')) = lower(:q)
               or lower(coalesce(p.referenceOem, '')) like lower(concat('%', :q, '%')))
            order by p.description
            """)
    Page<MasterProductEntity> searchAdmin(
            @Param("q") String q,
            @Param("active") boolean active,
            Pageable pageable);
}

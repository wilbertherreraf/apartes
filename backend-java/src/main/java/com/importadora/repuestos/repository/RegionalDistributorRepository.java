package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.RegionalDistributorEntity;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegionalDistributorRepository
        extends JpaRepository<RegionalDistributorEntity, Long> {

    List<RegionalDistributorEntity> findByActiveTrueOrderByNameAsc();

    @Query("""
            select d from RegionalDistributorEntity d
            where d.active = :active
              and (:q = '' or lower(d.name) like lower(concat('%', :q, '%')))
            order by d.name asc
            """)
    Page<RegionalDistributorEntity> searchAdmin(
            @Param("q") String q,
            @Param("active") boolean active,
            Pageable pageable);
}

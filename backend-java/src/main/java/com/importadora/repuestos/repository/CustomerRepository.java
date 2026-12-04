package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.CustomerEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<CustomerEntity, Long> {

    Page<CustomerEntity> findByActiveTrueOrderByOwnerNameAsc(Pageable pageable);

    boolean existsByCarnet(String carnet);

    boolean existsByCarnetAndIdNot(String carnet, Long id);

    Optional<CustomerEntity> findByCarnet(String carnet);

    /**
     * Listado del ABM: `owner_name` difuso (indice GIN), `phone` y `carnet`
     * exactos (4.1 del spec). `active` lo decide el servicio segun el rol.
     */
    @Query("""
            select c from CustomerEntity c
            where c.active = :active
              and (:q = ''
                   or lower(c.ownerName) like lower(concat('%', :q, '%'))
                   or c.phone = :q
                   or c.carnet = :q)
            order by c.ownerName asc
            """)
    Page<CustomerEntity> searchAdmin(
            @Param("q") String q,
            @Param("active") boolean active,
            Pageable pageable);
}

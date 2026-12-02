package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.RegionalDistributorEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionalDistributorRepository
        extends JpaRepository<RegionalDistributorEntity, Long> {

    List<RegionalDistributorEntity> findByActiveTrueOrderByNameAsc();
}

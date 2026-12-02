package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.SampleEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SampleRepository extends JpaRepository<SampleEntity, Long> {

    Page<SampleEntity> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

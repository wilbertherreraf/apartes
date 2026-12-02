package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.StagingProductEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StagingProductRepository extends JpaRepository<StagingProductEntity, Long> {

    List<StagingProductEntity> findByDocumentIdOrderByRowNumberAsc(Long documentId);

    long countByDocumentId(Long documentId);
}

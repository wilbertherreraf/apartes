package com.importadora.repuestos.repository;

import com.importadora.repuestos.entity.ImportDocumentEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportDocumentRepository extends JpaRepository<ImportDocumentEntity, Long> {

    List<ImportDocumentEntity> findAllByOrderByCreatedAtDesc();
}

package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.ImportDocumentSummary;
import com.importadora.repuestos.dto.ImportPreview;
import com.importadora.repuestos.dto.ImportProfileSummary;
import com.importadora.repuestos.dto.PublishSummary;
import java.util.List;

public interface ImportService {

    List<ImportProfileSummary> listProfiles();

    ImportPreview create(ImportCreateCommand command, Long userId);

    ImportPreview preview(Long documentId);

    PublishSummary publish(Long documentId, Long userId);

    List<ImportDocumentSummary> list();
}

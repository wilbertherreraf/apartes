package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.ImportDocumentSummary;
import com.importadora.repuestos.dto.ImportPreview;
import com.importadora.repuestos.dto.ImportProfileSummary;
import com.importadora.repuestos.dto.PublishSummary;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.service.ImportCreateCommand;
import com.importadora.repuestos.service.ImportService;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports")
@PreAuthorize("hasRole('ADMIN')")
public class ImportController {

    private final ImportService importService;
    private final CurrentUser currentUser;

    public ImportController(ImportService importService, CurrentUser currentUser) {
        this.importService = importService;
        this.currentUser = currentUser;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImportPreview create(
            @RequestParam("file") MultipartFile file,
            @RequestParam long profileId,
            @RequestParam BigDecimal porcentajeAdicion,
            @RequestParam BigDecimal tasaCambioUsdBs,
            @RequestParam(required = false) BigDecimal fleteTotal,
            @RequestParam(required = false) BigDecimal aduanaTotal,
            @RequestParam(required = false) BigDecimal polizaTotal) {
        if (file.isEmpty()) {
            throw new BusinessRuleException("El archivo está vacío");
        }
        try {
            ImportCreateCommand command = new ImportCreateCommand(
                    file.getOriginalFilename() == null ? "import.xlsx" : file.getOriginalFilename(),
                    file.getBytes(),
                    profileId,
                    porcentajeAdicion,
                    tasaCambioUsdBs,
                    fleteTotal,
                    aduanaTotal,
                    polizaTotal);
            return importService.create(command, currentUser.id());
        } catch (IOException ex) {
            throw new BusinessRuleException("No se pudo leer el archivo subido");
        }
    }

    @GetMapping
    public List<ImportDocumentSummary> list() {
        return importService.list();
    }

    /** Perfiles activos para poblar el selector del panel. */
    @GetMapping("/profiles")
    public List<ImportProfileSummary> profiles() {
        return importService.listProfiles();
    }

    @GetMapping("/{id}")
    public ImportPreview preview(@PathVariable Long id) {
        return importService.preview(id);
    }

    @PostMapping("/{id}/publish")
    public PublishSummary publish(@PathVariable Long id) {
        return importService.publish(id, currentUser.id());
    }
}

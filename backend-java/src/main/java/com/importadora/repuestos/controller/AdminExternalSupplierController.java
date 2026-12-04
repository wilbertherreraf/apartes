package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.ExternalSupplierRequest;
import com.importadora.repuestos.dto.ExternalSupplierResponse;
import com.importadora.repuestos.service.ExternalSupplierService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** ABM de proveedores externos: escritura ADMIN; APPROVER solo activos. */
@RestController
@RequestMapping("/api/admin/external-suppliers")
public class AdminExternalSupplierController {

    private final ExternalSupplierService supplierService;
    private final CurrentUser currentUser;

    public AdminExternalSupplierController(
            ExternalSupplierService supplierService, CurrentUser currentUser) {
        this.supplierService = supplierService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','APPROVER')")
    public Page<ExternalSupplierResponse> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return supplierService.search(currentUser.role(), active, q, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ExternalSupplierResponse create(@Valid @RequestBody ExternalSupplierRequest request) {
        return supplierService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ExternalSupplierResponse update(
            @PathVariable Long id, @Valid @RequestBody ExternalSupplierRequest request) {
        return supplierService.update(id, request);
    }
}

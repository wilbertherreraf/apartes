package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.MasterProductAdminResponse;
import com.importadora.repuestos.dto.MasterProductRequest;
import com.importadora.repuestos.service.ProductService;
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

/**
 * ABM de productos maestros: ADMIN recibe precios; APPROVER no. El filtro de
 * campos sensibles se resuelve en la capa service.
 */
@RestController
@RequestMapping("/api/admin/master-products")
public class AdminMasterProductController {

    private final ProductService productService;
    private final CurrentUser currentUser;

    public AdminMasterProductController(ProductService productService, CurrentUser currentUser) {
        this.productService = productService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','APPROVER')")
    public Page<?> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return productService.listForRole(currentUser.role(), active, q, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public MasterProductAdminResponse create(@Valid @RequestBody MasterProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public MasterProductAdminResponse update(
            @PathVariable Long id, @Valid @RequestBody MasterProductRequest request) {
        return productService.update(id, request);
    }
}

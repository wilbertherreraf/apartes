package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.RegionalDistributorRequest;
import com.importadora.repuestos.dto.RegionalDistributorResponse;
import com.importadora.repuestos.service.RegionalDistributorService;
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

/** ABM de distribuidores regionales: escritura ADMIN; DISTRIBUTOR solo activos. */
@RestController
@RequestMapping("/api/admin/regional-distributors")
public class AdminRegionalDistributorController {

    private final RegionalDistributorService distributorService;
    private final CurrentUser currentUser;

    public AdminRegionalDistributorController(
            RegionalDistributorService distributorService, CurrentUser currentUser) {
        this.distributorService = distributorService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','APPROVER','DISTRIBUTOR')")
    public Page<RegionalDistributorResponse> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return distributorService.search(currentUser.role(), active, q, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public RegionalDistributorResponse create(
            @Valid @RequestBody RegionalDistributorRequest request) {
        return distributorService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public RegionalDistributorResponse update(
            @PathVariable Long id, @Valid @RequestBody RegionalDistributorRequest request) {
        return distributorService.update(id, request);
    }
}

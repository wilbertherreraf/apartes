package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.CustomerRequest;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.dto.CustomerSummaryDetail;
import com.importadora.repuestos.service.CustomerService;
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

/** ABM de clientes: escritura solo ADMIN; APPROVER lee sin saldos. */
@RestController
@RequestMapping("/api/admin/customers")
public class AdminCustomerController {

    private final CustomerService customerService;
    private final CurrentUser currentUser;

    public AdminCustomerController(CustomerService customerService, CurrentUser currentUser) {
        this.customerService = customerService;
        this.currentUser = currentUser;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','APPROVER')")
    public Page<CustomerResponse> list(
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return customerService.list(currentUser.role(), active, q, page, size);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','APPROVER')")
    public CustomerResponse get(@PathVariable Long id) {
        return customerService.get(currentUser.role(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerResponse create(@Valid @RequestBody CustomerRequest request) {
        return customerService.create(request);
    }

    @GetMapping("/{id}/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerSummaryDetail summary(@PathVariable Long id) {
        return customerService.summary(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public CustomerResponse update(
            @PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        return customerService.update(id, request);
    }
}

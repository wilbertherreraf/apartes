package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.CustomerSummary;
import com.importadora.repuestos.service.CustomerService;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Lectura de clientes/saldos: la usan el aprobador y el panel de cobros. */
@RestController
@RequestMapping("/api/customers")
@PreAuthorize("hasAnyRole('ADMIN','APPROVER')")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    public Page<CustomerSummary> search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return customerService.search(q, page, size);
    }
}

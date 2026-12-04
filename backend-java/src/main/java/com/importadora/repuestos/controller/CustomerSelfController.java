package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.service.CustomerService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** El CUSTOMER solo consulta su propio registro (sin PIN). */
@RestController
@RequestMapping("/api/customers/me")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerSelfController {

    private final CustomerService customerService;
    private final CurrentUser currentUser;

    public CustomerSelfController(CustomerService customerService, CurrentUser currentUser) {
        this.customerService = customerService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public CustomerResponse me() {
        return customerService.getSelf(currentUser.id());
    }
}

package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.dto.PaymentUpdateRequest;
import com.importadora.repuestos.service.PaymentService;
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
 * ABM de cobros (solo ADMIN). No existe DELETE: la anulacion es
 * `PUT {voided:true}`; un DELETE sin mapear responde 405.
 */
@RestController
@RequestMapping("/api/admin/payments")
@PreAuthorize("hasRole('ADMIN')")
public class AdminPaymentController {

    private final PaymentService paymentService;
    private final CurrentUser currentUser;

    public AdminPaymentController(PaymentService paymentService, CurrentUser currentUser) {
        this.paymentService = paymentService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public Page<PaymentSummary> list(
            @RequestParam(defaultValue = "false") boolean voided,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return paymentService.listAdmin(q, voided, customerId, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PaymentSummary create(@Valid @RequestBody PaymentCreateRequest request) {
        return paymentService.create(request);
    }

    @PutMapping("/{id}")
    public PaymentSummary update(
            @PathVariable Long id, @RequestBody PaymentUpdateRequest request) {
        return paymentService.update(id, request);
    }
}

package com.importadora.repuestos.controller;

import com.importadora.repuestos.config.CurrentUser;
import com.importadora.repuestos.dto.CreditRejectRequest;
import com.importadora.repuestos.dto.CreditRequestSummary;
import com.importadora.repuestos.service.CreditRequestService;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Decision manual de credito. Solo APPROVER (o ADMIN) ve y decide solicitudes;
 * el CUSTOMER no puede aprobarse a si mismo.
 */
@RestController
@RequestMapping("/api/credit-requests")
@PreAuthorize("hasAnyRole('ADMIN','APPROVER')")
public class CreditRequestController {

    private final CreditRequestService creditRequestService;
    private final CurrentUser currentUser;

    public CreditRequestController(
            CreditRequestService creditRequestService,
            CurrentUser currentUser) {
        this.creditRequestService = creditRequestService;
        this.currentUser = currentUser;
    }

    /** Sin `status` devuelve todas; `status=PENDING` es la cola de trabajo. */
    @GetMapping
    public Page<CreditRequestSummary> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return creditRequestService.list(status, page, size);
    }

    @PostMapping("/{id}/approve")
    public CreditRequestSummary approve(@PathVariable Long id) {
        return creditRequestService.approve(id, currentUser.id());
    }

    @PostMapping("/{id}/reject")
    public CreditRequestSummary reject(
            @PathVariable Long id,
            @RequestBody CreditRejectRequest request) {
        return creditRequestService.reject(
                id, request == null ? null : request.reason(), currentUser.id());
    }
}

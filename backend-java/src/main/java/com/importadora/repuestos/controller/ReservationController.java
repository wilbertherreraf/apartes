package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.ReservationSummary;
import com.importadora.repuestos.service.ReservationService;
import org.springframework.data.domain.Page;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Reservas de stock visibles para el ADMIN (spec 4.4). */
@RestController
@RequestMapping("/api/reservations")
@PreAuthorize("hasRole('ADMIN')")
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @GetMapping
    public Page<ReservationSummary> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return reservationService.list(status, customerId, page, size);
    }
}

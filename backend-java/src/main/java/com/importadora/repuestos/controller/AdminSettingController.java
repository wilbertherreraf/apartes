package com.importadora.repuestos.controller;

import com.importadora.repuestos.dto.ReservationTtlRequest;
import com.importadora.repuestos.dto.ReservationTtlResponse;
import com.importadora.repuestos.service.SettingService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings del panel (solo ADMIN). */
@RestController
@RequestMapping("/api/admin/settings")
@PreAuthorize("hasRole('ADMIN')")
public class AdminSettingController {

    private final SettingService settingService;

    public AdminSettingController(SettingService settingService) {
        this.settingService = settingService;
    }

    @GetMapping
    public ReservationTtlResponse reservationTtl() {
        return new ReservationTtlResponse(settingService.reservationTtlHours());
    }

    /**
     * `hours` nulo se manda como 0: la regla 1-720 vive en el servicio y
     * responde 422.
     */
    @PutMapping("/reservation-ttl-hours")
    public ReservationTtlResponse updateReservationTtl(
            @RequestBody(required = false) ReservationTtlRequest request) {
        int hours = request == null || request.hours() == null ? 0 : request.hours();
        return new ReservationTtlResponse(settingService.updateReservationTtlHours(hours));
    }
}

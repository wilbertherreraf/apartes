package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.ReservationSummary;
import org.springframework.data.domain.Page;

/** Listado de reservas del panel (solo ADMIN). */
public interface ReservationService {

    Page<ReservationSummary> list(String status, Long customerId, int page, int size);
}

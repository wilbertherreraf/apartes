package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.CreditRequestSummary;
import org.springframework.data.domain.Page;

/** Decision manual de credito: PENDING -> APPROVED | REJECTED. */
public interface CreditRequestService {

    Page<CreditRequestSummary> list(String status, int page, int size);

    CreditRequestSummary approve(Long id, Long userId);

    CreditRequestSummary reject(Long id, String reason, Long userId);
}

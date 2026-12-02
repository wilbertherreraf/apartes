package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import org.springframework.data.domain.Page;

public interface PaymentService {

    /** ADMIN ve todos; DISTRIBUTOR solo los de su zona (AGENTS.md §7). */
    Page<PaymentSummary> list(Long userId, int page, int size);

    PaymentSummary create(PaymentCreateRequest request);
}

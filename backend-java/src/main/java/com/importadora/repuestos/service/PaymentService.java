package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.PaymentCreateRequest;
import com.importadora.repuestos.dto.PaymentSummary;
import com.importadora.repuestos.dto.PaymentUpdateRequest;
import org.springframework.data.domain.Page;

public interface PaymentService {

    /**
     * ADMIN ve todos; DISTRIBUTOR solo los que recibio el mismo;
     * CUSTOMER solo los de su `customer_id`. `voided=true` es solo ADMIN.
     */
    Page<PaymentSummary> list(Long userId, Boolean voided, int page, int size);

    /** Listado del ABM (solo ADMIN): filtra por `voided`, `reference` y cliente. */
    Page<PaymentSummary> listAdmin(
            String query, boolean voided, Long customerId, int page, int size);

    PaymentSummary create(PaymentCreateRequest request);

    PaymentSummary update(Long id, PaymentUpdateRequest request);
}

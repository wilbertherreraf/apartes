package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.CustomerRequest;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.dto.CustomerSummary;
import org.springframework.data.domain.Page;

public interface CustomerService {

    /** Selector del panel (ADMIN): solo activos. */
    Page<CustomerSummary> search(String query, int page, int size);

    /**
     * Listado del ABM. ADMIN ve todo (saldos incluidos) y puede pedir
     * `active=false`; APPROVER solo activos y sin saldos. Otro rol -> 403.
     */
    Page<CustomerResponse> list(String role, Boolean active, String query, int page, int size);

    /** Detalle del ABM con las mismas reglas de visibilidad que el listado. */
    CustomerResponse get(String role, Long id);

    /** Registro propio del CUSTOMER (incluye saldo y limite, sin PIN). */
    CustomerResponse getSelf(Long userId);

    CustomerResponse create(CustomerRequest request);

    CustomerResponse update(Long id, CustomerRequest request);
}

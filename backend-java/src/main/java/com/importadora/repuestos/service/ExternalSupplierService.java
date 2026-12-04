package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.ExternalSupplierRequest;
import com.importadora.repuestos.dto.ExternalSupplierResponse;
import org.springframework.data.domain.Page;

public interface ExternalSupplierService {

    Page<ExternalSupplierResponse> search(String role, Boolean active, String query, int page, int size);

    ExternalSupplierResponse create(ExternalSupplierRequest request);

    ExternalSupplierResponse update(Long id, ExternalSupplierRequest request);
}

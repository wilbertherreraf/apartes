package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.MasterProductAdminResponse;
import com.importadora.repuestos.dto.MasterProductRequest;
import com.importadora.repuestos.dto.ProductSummary;
import org.springframework.data.domain.Page;

public interface ProductService {

    /** Catalogo de venta (ADMIN/CUSTOMER): solo activos, con precio vigente. */
    Page<ProductSummary> search(String query, int page, int size);

    /** Listado del ABM: ADMIN recibe precios; APPROVER no. */
    Page<?> listForRole(String role, Boolean active, String query, int page, int size);

    MasterProductAdminResponse create(MasterProductRequest request);

    MasterProductAdminResponse update(Long id, MasterProductRequest request);
}

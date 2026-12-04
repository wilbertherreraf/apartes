package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.ExternalSupplierRequest;
import com.importadora.repuestos.dto.ExternalSupplierResponse;
import com.importadora.repuestos.entity.ExternalSupplierEntity;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.ExternalSupplierRepository;
import com.importadora.repuestos.service.ExternalSupplierService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ExternalSupplierServiceImpl implements ExternalSupplierService {

    private static final String ADMIN = "ADMIN";
    private static final String APPROVER = "APPROVER";

    private final ExternalSupplierRepository suppliers;

    public ExternalSupplierServiceImpl(ExternalSupplierRepository suppliers) {
        this.suppliers = suppliers;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExternalSupplierResponse> search(
            String role, Boolean active, String query, int page, int size) {
        boolean admin = ADMIN.equals(role);
        if (!admin && !APPROVER.equals(role)) {
            throw new AccessDeniedException("Rol sin acceso a proveedores");
        }
        if (!admin && Boolean.FALSE.equals(active)) {
            throw new AccessDeniedException("Solo ADMIN puede listar proveedores inactivos");
        }

        boolean filter = PageSupport.filterDefault(active);
        PageRequest pageable = PageSupport.pageable(page, size);
        String term = StringUtils.hasText(query) ? query.trim() : "";
        return suppliers.searchAdmin(term, filter, pageable).map(ExternalSupplierServiceImpl::toResponse);
    }

    @Override
    @Transactional
    public ExternalSupplierResponse create(ExternalSupplierRequest request) {
        ExternalSupplierEntity supplier = ExternalSupplierEntity.create(
                request.name().trim(),
                normalizeOptional(request.country()),
                request.active() == null || request.active());
        return toResponse(suppliers.save(supplier));
    }

    @Override
    @Transactional
    public ExternalSupplierResponse update(Long id, ExternalSupplierRequest request) {
        ExternalSupplierEntity supplier = suppliers.findById(id)
                .orElseThrow(() -> new NotFoundException("Proveedor no encontrado"));
        supplier.update(
                request.name().trim(),
                normalizeOptional(request.country()),
                request.active() == null ? supplier.isActive() : request.active());
        return toResponse(suppliers.save(supplier));
    }

    private static ExternalSupplierResponse toResponse(ExternalSupplierEntity supplier) {
        return new ExternalSupplierResponse(
                supplier.getId(),
                supplier.getName(),
                supplier.getCountry(),
                supplier.isActive());
    }

    private static String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}

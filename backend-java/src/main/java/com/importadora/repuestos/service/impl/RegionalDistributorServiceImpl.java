package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.RegionalDistributorRequest;
import com.importadora.repuestos.dto.RegionalDistributorResponse;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.service.RegionalDistributorService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class RegionalDistributorServiceImpl implements RegionalDistributorService {

    private static final String ADMIN = "ADMIN";
    private static final String APPROVER = "APPROVER";
    private static final String DISTRIBUTOR = "DISTRIBUTOR";

    private final RegionalDistributorRepository distributors;

    public RegionalDistributorServiceImpl(RegionalDistributorRepository distributors) {
        this.distributors = distributors;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<RegionalDistributorResponse> search(
            String role, Boolean active, String query, int page, int size) {
        boolean admin = ADMIN.equals(role);
        if (!admin && !APPROVER.equals(role) && !DISTRIBUTOR.equals(role)) {
            throw new AccessDeniedException("Rol sin acceso a distribuidores");
        }
        if (!admin && Boolean.FALSE.equals(active)) {
            throw new AccessDeniedException("Solo ADMIN puede listar distribuidores inactivos");
        }

        boolean filter = PageSupport.filterDefault(active);
        PageRequest pageable = PageSupport.pageable(page, size);
        String term = StringUtils.hasText(query) ? query.trim() : "";
        return distributors.searchAdmin(term, filter, pageable)
                .map(RegionalDistributorServiceImpl::toResponse);
    }

    @Override
    @Transactional
    public RegionalDistributorResponse create(RegionalDistributorRequest request) {
        RegionalDistributorEntity distributor = RegionalDistributorEntity.create(
                request.name().trim(),
                request.zone().trim(),
                request.active() == null || request.active());
        return toResponse(distributors.save(distributor));
    }

    @Override
    @Transactional
    public RegionalDistributorResponse update(Long id, RegionalDistributorRequest request) {
        RegionalDistributorEntity distributor = distributors.findById(id)
                .orElseThrow(() -> new NotFoundException("Distribuidor no encontrado"));
        distributor.update(
                request.name().trim(),
                request.zone().trim(),
                request.active() == null ? distributor.isActive() : request.active());
        return toResponse(distributors.save(distributor));
    }

    private static RegionalDistributorResponse toResponse(RegionalDistributorEntity distributor) {
        return new RegionalDistributorResponse(
                distributor.getId(),
                distributor.getName(),
                distributor.getZone(),
                distributor.isActive());
    }
}

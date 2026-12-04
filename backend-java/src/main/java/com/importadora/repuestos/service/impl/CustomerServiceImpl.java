package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.CustomerRequest;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.dto.CustomerSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.CustomerService;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class CustomerServiceImpl implements CustomerService {

    private static final String ADMIN = "ADMIN";
    private static final String APPROVER = "APPROVER";

    private final CustomerRepository customers;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public CustomerServiceImpl(
            CustomerRepository customers,
            UserRepository users,
            PasswordEncoder passwordEncoder) {
        this.customers = customers;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerSummary> search(String query, int page, int size) {
        PageRequest pageable = PageSupport.pageable(page, size);
        return customers.searchAdmin(normalizeQuery(query), true, pageable)
                .map(customer -> new CustomerSummary(
                        customer.getId(),
                        customer.getOwnerName(),
                        customer.getPhone(),
                        customer.getInformativeCreditLimit(),
                        customer.getCurrentBalance()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CustomerResponse> list(
            String role, Boolean active, String query, int page, int size) {
        boolean admin = ADMIN.equals(role);
        requireReadRole(role);
        requireActivePermission(role, active);

        boolean filter = PageSupport.filterDefault(active);
        PageRequest pageable = PageSupport.pageable(page, size);
        return customers.searchAdmin(normalizeQuery(query), filter, pageable)
                .map(customer -> toResponse(customer, admin));
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse get(String role, Long id) {
        boolean admin = ADMIN.equals(role);
        requireReadRole(role);
        CustomerEntity customer = customers.findById(id)
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));
        if (!admin && !customer.isActive()) {
            throw new NotFoundException("Cliente no encontrado");
        }
        return toResponse(customer, admin);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerResponse getSelf(Long userId) {
        UserEntity user = users.findById(userId)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
        if (user.getCustomerId() == null) {
            throw new NotFoundException("El usuario no tiene cliente asociado");
        }
        CustomerEntity customer = customers.findById(user.getCustomerId())
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));
        return toResponse(customer, true);
    }

    @Override
    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        if (!StringUtils.hasText(request.pin())) {
            throw new BadRequestException("pin es obligatorio al crear un cliente");
        }
        String carnet = normalizeOptional(request.carnet());
        if (carnet != null && customers.existsByCarnet(carnet)) {
            throw new ConflictException("Ya existe un cliente con ese carnet");
        }

        CustomerEntity customer = CustomerEntity.create(
                request.ownerName().trim(),
                normalizeOptional(request.zone()),
                normalizeOptional(request.phone()),
                carnet,
                request.informativeCreditLimit() == null
                        ? BigDecimal.ZERO
                        : request.informativeCreditLimit(),
                passwordEncoder.encode(request.pin()),
                request.active() == null || request.active());
        return toResponse(customers.save(customer), true);
    }

    @Override
    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request) {
        CustomerEntity customer = customers.findById(id)
                .orElseThrow(() -> new NotFoundException("Cliente no encontrado"));

        String carnet = normalizeOptional(request.carnet());
        if (carnet != null && customers.existsByCarnetAndIdNot(carnet, id)) {
            throw new ConflictException("Ya existe un cliente con ese carnet");
        }

        customer.update(
                request.ownerName().trim(),
                normalizeOptional(request.zone()),
                normalizeOptional(request.phone()),
                carnet,
                request.informativeCreditLimit() == null
                        ? BigDecimal.ZERO
                        : request.informativeCreditLimit(),
                request.active() == null ? customer.isActive() : request.active());

        if (StringUtils.hasText(request.pin())) {
            customer.changePinHash(passwordEncoder.encode(request.pin()));
        }
        return toResponse(customers.save(customer), true);
    }

    private static void requireReadRole(String role) {
        if (!ADMIN.equals(role) && !APPROVER.equals(role)) {
            throw new AccessDeniedException("Rol sin acceso a clientes");
        }
    }

    private static void requireActivePermission(String role, Boolean active) {
        if (!ADMIN.equals(role) && Boolean.FALSE.equals(active)) {
            throw new AccessDeniedException("Solo ADMIN puede listar clientes inactivos");
        }
    }

    private static CustomerResponse toResponse(CustomerEntity customer, boolean withBalances) {
        return new CustomerResponse(
                customer.getId(),
                customer.getOwnerName(),
                customer.getZone(),
                customer.getPhone(),
                customer.getCarnet(),
                withBalances ? customer.getInformativeCreditLimit() : null,
                withBalances ? customer.getCurrentBalance() : null,
                customer.isActive());
    }

    private static String normalizeQuery(String query) {
        return StringUtils.hasText(query) ? query.trim() : "";
    }

    private static String normalizeOptional(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}

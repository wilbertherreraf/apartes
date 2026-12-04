package com.importadora.repuestos.service.impl;

import com.importadora.repuestos.dto.UserRequest;
import com.importadora.repuestos.dto.UserResponse;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.exception.NotFoundException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.UserRepository;
import com.importadora.repuestos.service.UserService;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class UserServiceImpl implements UserService {

    private static final Set<String> ROLES = Set.of("ADMIN", "APPROVER", "DISTRIBUTOR", "CUSTOMER");
    private static final int MIN_PASSWORD = 8;

    private final UserRepository users;
    private final CustomerRepository customers;
    private final RegionalDistributorRepository distributors;
    private final PasswordEncoder passwordEncoder;

    public UserServiceImpl(
            UserRepository users,
            CustomerRepository customers,
            RegionalDistributorRepository distributors,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.customers = customers;
        this.distributors = distributors;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserResponse> search(Boolean active, String query, int page, int size) {
        boolean filter = PageSupport.filterDefault(active);
        PageRequest pageable = PageSupport.pageable(page, size);
        Page<UserEntity> found = StringUtils.hasText(query)
                ? users.findByActiveAndEmailIgnoreCase(filter, query.trim(), pageable)
                : users.findByActiveOrderByEmailAsc(filter, pageable);
        return found.map(UserServiceImpl::toResponse);
    }

    @Override
    @Transactional
    public UserResponse create(UserRequest request) {
        requirePassword(request.password());
        String email = normalizeEmail(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Ya existe un usuario con ese email");
        }

        String role = normalizeRole(request.role());
        validateRoleTargets(role, request.customerId(), request.distributorId());

        UserEntity user = UserEntity.create(
                email,
                passwordEncoder.encode(request.password()),
                role,
                request.active() == null || request.active(),
                request.customerId(),
                request.distributorId());
        return toResponse(users.save(user));
    }

    @Override
    @Transactional
    public UserResponse update(Long id, Long currentUserId, UserRequest request) {
        UserEntity user = users.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        String email = normalizeEmail(request.email());
        if (!email.equalsIgnoreCase(user.getEmail())
                && users.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflictException("Ya existe un usuario con ese email");
        }

        String role = normalizeRole(request.role());
        validateRoleTargets(role, request.customerId(), request.distributorId());
        boolean active = request.active() == null ? user.isActive() : request.active();

        if (id.equals(currentUserId)) {
            if (!active) {
                throw new BusinessRuleException("Un ADMIN no puede desactivarse a si mismo");
            }
            if (!"ADMIN".equals(role)) {
                throw new BusinessRuleException("Un ADMIN no puede cambiarse su propio rol");
            }
        }

        boolean removesActiveAdmin = "ADMIN".equals(user.getRole())
                && user.isActive()
                && (!"ADMIN".equals(role) || !active);
        if (removesActiveAdmin && users.countByRoleAndActiveTrue("ADMIN") <= 1) {
            throw new BusinessRuleException("No se puede desactivar ni cambiar de rol al ultimo ADMIN activo");
        }

        if (StringUtils.hasText(request.password())) {
            requirePassword(request.password());
            user.changePasswordHash(passwordEncoder.encode(request.password()));
        }

        user.update(email, role, active, request.customerId(), request.distributorId());
        return toResponse(users.save(user));
    }

    /** Consistencia rol <-> referencia (spec 3.2, 422). */
    private void validateRoleTargets(String role, Long customerId, Long distributorId) {
        switch (role) {
            case "CUSTOMER" -> {
                if (customerId == null) {
                    throw new BusinessRuleException("role CUSTOMER exige customerId");
                }
                if (distributorId != null) {
                    throw new BusinessRuleException("role CUSTOMER no admite distributorId");
                }
                requireActiveCustomer(customerId);
            }
            case "DISTRIBUTOR" -> {
                if (distributorId == null) {
                    throw new BusinessRuleException("role DISTRIBUTOR exige distributorId");
                }
                if (customerId != null) {
                    throw new BusinessRuleException("role DISTRIBUTOR no admite customerId");
                }
                requireActiveDistributor(distributorId);
            }
            default -> {
                if (customerId != null || distributorId != null) {
                    throw new BusinessRuleException("role " + role + " no admite customerId ni distributorId");
                }
            }
        }
    }

    private void requireActiveCustomer(Long customerId) {
        CustomerEntity customer = customers.findById(customerId)
                .orElseThrow(() -> new BusinessRuleException("El cliente indicado no existe"));
        if (!customer.isActive()) {
            throw new BusinessRuleException("El cliente indicado no esta activo");
        }
    }

    private void requireActiveDistributor(Long distributorId) {
        RegionalDistributorEntity distributor = distributors.findById(distributorId)
                .orElseThrow(() -> new BusinessRuleException("El distribuidor indicado no existe"));
        if (!distributor.isActive()) {
            throw new BusinessRuleException("El distribuidor indicado no esta activo");
        }
    }

    private static void requirePassword(String password) {
        if (!StringUtils.hasText(password) || password.length() < MIN_PASSWORD) {
            throw new BadRequestException("password debe tener al menos " + MIN_PASSWORD + " caracteres");
        }
    }

    private static String normalizeRole(String role) {
        if (!StringUtils.hasText(role)) {
            throw new BadRequestException("role es obligatorio");
        }
        String normalized = role.trim().toUpperCase(Locale.ROOT);
        if (!ROLES.contains(normalized)) {
            throw new BadRequestException("role invalido: " + role);
        }
        return normalized;
    }

    private static String normalizeEmail(String email) {
        if (!StringUtils.hasText(email)) {
            throw new BadRequestException("email es obligatorio");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static UserResponse toResponse(UserEntity user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getRole(),
                user.isActive(),
                user.getCustomerId(),
                user.getDistributorId());
    }
}

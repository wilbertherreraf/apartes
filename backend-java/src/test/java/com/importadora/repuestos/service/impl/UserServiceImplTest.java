package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.UserRequest;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Reglas del ABM de usuarios: password, rol↔referencia y proteccion del ADMIN. */
@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    private UserRepository users;

    @Mock
    private CustomerRepository customers;

    @Mock
    private RegionalDistributorRepository distributors;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl(users, customers, distributors, passwordEncoder);
    }

    @Test
    void createRejectsShortPassword() {
        UserRequest request = new UserRequest(
                "nuevo@importadora.local", "ADMIN", true, "corta", null, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("8");
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(users.existsByEmailIgnoreCase("admin@importadora.local")).thenReturn(true);
        UserRequest request = new UserRequest(
                "admin@importadora.local", "ADMIN", true, "Cambiar123!", null, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("email");
    }

    @Test
    void customerRoleRequiresCustomerId() {
        UserRequest request = new UserRequest(
                "tienda@demo.local", "CUSTOMER", true, "Cambiar123!", null, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("customerId");
    }

    @Test
    void customerRoleRejectsDistributorId() {
        UserRequest request = new UserRequest(
                "tienda@demo.local", "CUSTOMER", true, "Cambiar123!", 1L, 2L);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("distributorId");
    }

    @Test
    void distributorRoleRequiresDistributorId() {
        UserRequest request = new UserRequest(
                "dist@demo.local", "DISTRIBUTOR", true, "Cambiar123!", null, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("distributorId");
    }

    @Test
    void adminRoleRejectsReferences() {
        UserRequest request = new UserRequest(
                "admin2@importadora.local", "ADMIN", true, "Cambiar123!", 1L, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no admite");
    }

    @Test
    void customerReferenceMustBeActive() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, "hash", false);
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        UserRequest request = new UserRequest(
                "tienda@demo.local", "CUSTOMER", true, "Cambiar123!", 1L, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no esta activo");
    }

    @Test
    void distributorReferenceMustBeActive() {
        RegionalDistributorEntity distributor =
                RegionalDistributorEntity.create("Demo", "Cochabamba", false);
        when(distributors.findById(2L)).thenReturn(Optional.of(distributor));
        UserRequest request = new UserRequest(
                "dist@demo.local", "DISTRIBUTOR", true, "Cambiar123!", null, 2L);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("no esta activo");
    }

    @Test
    void adminCannotDeactivateSelf() {
        UserEntity user = mock(UserEntity.class);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        UserRequest request = new UserRequest(
                "admin@importadora.local", "ADMIN", false, null, null, null);

        assertThatThrownBy(() -> service.update(1L, 1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("desactivarse");
    }

    @Test
    void adminCannotChangeOwnRole() {
        UserEntity user = mock(UserEntity.class);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        UserRequest request = new UserRequest(
                "admin@importadora.local", "APPROVER", true, null, null, null);

        assertThatThrownBy(() -> service.update(1L, 1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("propio rol");
    }

    @Test
    void cannotDeactivateLastActiveAdmin() {
        UserEntity user = user("otro@importadora.local", "ADMIN", true);
        when(users.findById(2L)).thenReturn(Optional.of(user));
        when(users.countByRoleAndActiveTrue("ADMIN")).thenReturn(1L);
        UserRequest request = new UserRequest(
                "otro@importadora.local", "ADMIN", false, null, null, null);

        assertThatThrownBy(() -> service.update(2L, 1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ultimo ADMIN");
    }

    @Test
    void cannotChangeRoleOfLastActiveAdmin() {
        UserEntity user = user("otro@importadora.local", "ADMIN", true);
        when(users.findById(2L)).thenReturn(Optional.of(user));
        when(users.countByRoleAndActiveTrue("ADMIN")).thenReturn(1L);
        UserRequest request = new UserRequest(
                "otro@importadora.local", "APPROVER", true, null, null, null);

        assertThatThrownBy(() -> service.update(2L, 1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ultimo ADMIN");
    }

    private static UserEntity user(String email, String role, boolean active) {
        UserEntity user = mock(UserEntity.class);
        when(user.getEmail()).thenReturn(email);
        when(user.getRole()).thenReturn(role);
        when(user.isActive()).thenReturn(active);
        return user;
    }
}

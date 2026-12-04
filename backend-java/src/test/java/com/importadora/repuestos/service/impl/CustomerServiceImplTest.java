package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.CustomerRequest;
import com.importadora.repuestos.dto.CustomerResponse;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Reglas del ABM de clientes: validaciones, duplicados y filtrado por rol. */
@ExtendWith(MockitoExtension.class)
class CustomerServiceImplTest {

    @Mock
    private CustomerRepository customers;

    @Mock
    private UserRepository users;

    @Mock
    private PasswordEncoder passwordEncoder;

    private CustomerServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CustomerServiceImpl(customers, users, passwordEncoder);
    }

    @Test
    void createRequiresPin() {
        CustomerRequest request = new CustomerRequest(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, null, true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("pin");
    }

    @Test
    void createRejectsDuplicateCarnet() {
        when(customers.existsByCarnet("1234567")).thenReturn(true);
        CustomerRequest request = new CustomerRequest(
                "Tienda Demo", null, null, "1234567", BigDecimal.ZERO, "1234", true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("carnet");
    }

    @Test
    void createHashesPinAndStoresOwnerName() {
        when(passwordEncoder.encode("1234")).thenReturn("hash");
        when(customers.save(any(CustomerEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        CustomerRequest request = new CustomerRequest(
                "  Tienda Demo  ", null, "+59170000000", "1234567-CB", BigDecimal.TEN, "1234", true);

        CustomerResponse response = service.create(request);

        assertThat(response.ownerName()).isEqualTo("Tienda Demo");
        assertThat(response.phone()).isEqualTo("+59170000000");
        assertThat(response.carnet()).isEqualTo("1234567-CB");
        assertThat(response.informativeCreditLimit()).isEqualByComparingTo("10");
    }

    @Test
    void createStoresNullZoneWhenBlank() {
        when(customers.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerResponse created = service.create(new CustomerRequest(
                "Tienda Demo", "  ", null, "1234567", new BigDecimal("500"),
                "1234", true));

        assertThat(created.zone()).isNull();
    }

    @Test
    void approverListOmitsBalances() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, new BigDecimal("500.00"), "hash", true);
        PageRequest pageable = PageRequest.of(0, 20);
        when(customers.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(customer), pageable, 1));

        Page<CustomerResponse> page = service.list("APPROVER", null, "", 0, 20);

        CustomerResponse response = page.getContent().getFirst();
        assertThat(response.ownerName()).isEqualTo("Tienda Demo");
        assertThat(response.informativeCreditLimit()).isNull();
        assertThat(response.currentBalance()).isNull();
    }

    @Test
    void nonAdminCannotListInactiveCustomers() {
        assertThatThrownBy(() -> service.list("APPROVER", false, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void customerCannotListAdminCustomers() {
        assertThatThrownBy(() -> service.list("CUSTOMER", null, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void updateRejectsDuplicateCarnet() {
        CustomerEntity customer = CustomerEntity.create(
                "Tienda Demo", null, null, null, BigDecimal.ZERO, "hash", true);
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(customers.existsByCarnetAndIdNot("7654321", 1L)).thenReturn(true);
        CustomerRequest request = new CustomerRequest(
                "Tienda Demo", null, null, "7654321", BigDecimal.ZERO, null, true);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectsInvalidPageSize() {
        assertThatThrownBy(() -> service.list("ADMIN", null, "", 0, 101))
                .isInstanceOf(BadRequestException.class);
    }
}

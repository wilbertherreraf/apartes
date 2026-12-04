package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.ExternalSupplierResponse;
import com.importadora.repuestos.entity.ExternalSupplierEntity;
import com.importadora.repuestos.repository.ExternalSupplierRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

/** ABM de proveedores: APPROVER solo activos; CUSTOMER sin acceso. */
@ExtendWith(MockitoExtension.class)
class ExternalSupplierServiceImplTest {

    @Mock
    private ExternalSupplierRepository suppliers;

    private ExternalSupplierServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ExternalSupplierServiceImpl(suppliers);
    }

    @Test
    void approverListsActiveSuppliers() {
        ExternalSupplierEntity supplier = supplier();
        PageRequest pageable = PageRequest.of(0, 20);
        when(suppliers.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(supplier), pageable, 1));

        Page<ExternalSupplierResponse> page = service.search("APPROVER", null, "", 0, 20);

        assertThat(page.getContent().getFirst().name()).isEqualTo("Proveedor Demo");
        assertThat(page.getContent().getFirst().active()).isTrue();
    }

    @Test
    void nonAdminCannotListInactiveSuppliers() {
        assertThatThrownBy(() -> service.search("APPROVER", false, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void customerHasNoAccess() {
        assertThatThrownBy(() -> service.search("CUSTOMER", null, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static ExternalSupplierEntity supplier() {
        ExternalSupplierEntity supplier = mock(ExternalSupplierEntity.class);
        when(supplier.getId()).thenReturn(1L);
        when(supplier.getName()).thenReturn("Proveedor Demo");
        when(supplier.isActive()).thenReturn(true);
        return supplier;
    }
}

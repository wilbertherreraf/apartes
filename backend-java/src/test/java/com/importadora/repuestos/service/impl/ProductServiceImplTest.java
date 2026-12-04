package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.MasterProductAdminResponse;
import com.importadora.repuestos.dto.MasterProductRequest;
import com.importadora.repuestos.dto.MasterProductResponse;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.exception.ConflictException;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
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

/** Reglas del ABM de productos maestros y filtrado de precios por rol. */
@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock
    private MasterProductRepository products;

    @Mock
    private SupplierReferenceRepository references;

    private ProductServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ProductServiceImpl(products, references);
    }

    @Test
    void createRejectsDuplicateInternalCode() {
        when(products.existsByInternalCode("IMP-1")).thenReturn(true);
        MasterProductRequest request = new MasterProductRequest(
                "IMP-1", "Filtro", null, null, null, true);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("internalCode");
    }

    @Test
    void updateRejectsInternalCodeChange() {
        MasterProductEntity product = mock(MasterProductEntity.class);
        when(product.getInternalCode()).thenReturn("IMP-1");
        when(products.findById(1L)).thenReturn(Optional.of(product));
        MasterProductRequest request = new MasterProductRequest(
                "IMP-2", "Filtro", null, null, null, true);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("inmutable");
    }

    @Test
    void approverListHasNoPrices() {
        MasterProductEntity product = product(1L);
        PageRequest pageable = PageRequest.of(0, 20);
        when(products.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(product), pageable, 1));

        Page<?> page = service.listForRole("APPROVER", null, "", 0, 20);

        Object row = page.getContent().getFirst();
        assertThat(row).isInstanceOf(MasterProductResponse.class);
        assertThat(row).isNotInstanceOf(MasterProductAdminResponse.class);
    }

    @Test
    void adminListReadsPricesFromLatestPublishedDocument() {
        MasterProductEntity product = product(1L);
        PageRequest pageable = PageRequest.of(0, 20);
        when(products.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(product), pageable, 1));
        when(references.findLatestPublishedPrices(List.of(1L)))
                .thenReturn(List.<Object[]>of(new Object[] {
                        1L, new BigDecimal("10.00"), "USD",
                        new BigDecimal("12.00"), new BigDecimal("6.96")}));

        Page<?> page = service.listForRole("ADMIN", null, "", 0, 20);

        MasterProductAdminResponse row = (MasterProductAdminResponse) page.getContent().getFirst();
        assertThat(row.costOriginalUsd()).isEqualByComparingTo("10.00");
        assertThat(row.tasaCambioUsdBs()).isEqualByComparingTo("6.96");
        assertThat(row.salePriceBs()).isEqualByComparingTo("12.00");
    }

    @Test
    void adminListWithoutReferenceReturnsNullPrices() {
        MasterProductEntity product = product(1L);
        PageRequest pageable = PageRequest.of(0, 20);
        when(products.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(product), pageable, 1));
        when(references.findLatestPublishedPrices(List.of(1L))).thenReturn(List.of());

        Page<?> page = service.listForRole("ADMIN", null, "", 0, 20);

        MasterProductAdminResponse row = (MasterProductAdminResponse) page.getContent().getFirst();
        assertThat(row.salePriceBs()).isNull();
        assertThat(row.costOriginalUsd()).isNull();
    }

    @Test
    void nonAdminCannotListInactiveProducts() {
        assertThatThrownBy(() -> service.listForRole("APPROVER", false, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void customerCannotListMasterProducts() {
        assertThatThrownBy(() -> service.listForRole("CUSTOMER", null, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createStoresProduct() {
        when(products.save(any(MasterProductEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(references.findLatestPublishedPrices(any())).thenReturn(List.of());
        MasterProductRequest request = new MasterProductRequest(
                "IMP-9", "Filtro", "Mann", "Toyota", "90915", true);

        MasterProductAdminResponse response = service.create(request);

        assertThat(response.internalCode()).isEqualTo("IMP-9");
        assertThat(response.description()).isEqualTo("Filtro");
        assertThat(response.active()).isTrue();
    }

    private static MasterProductEntity product(Long id) {
        MasterProductEntity product = mock(MasterProductEntity.class);
        when(product.getId()).thenReturn(id);
        when(product.getInternalCode()).thenReturn("IMP-1");
        when(product.getDescription()).thenReturn("Filtro");
        when(product.isActive()).thenReturn(true);
        return product;
    }
}

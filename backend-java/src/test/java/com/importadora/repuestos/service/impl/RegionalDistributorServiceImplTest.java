package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.RegionalDistributorResponse;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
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

/** ABM de distribuidores: APPROVER y DISTRIBUTOR solo activos. */
@ExtendWith(MockitoExtension.class)
class RegionalDistributorServiceImplTest {

    @Mock
    private RegionalDistributorRepository distributors;

    private RegionalDistributorServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RegionalDistributorServiceImpl(distributors);
    }

    @Test
    void approverListsActiveDistributors() {
        RegionalDistributorEntity distributor = distributor();
        PageRequest pageable = PageRequest.of(0, 20);
        when(distributors.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(distributor), pageable, 1));

        Page<RegionalDistributorResponse> page = service.search("APPROVER", null, "", 0, 20);

        assertThat(page.getContent().getFirst().name()).isEqualTo("Distribuidora Demo");
        assertThat(page.getContent().getFirst().zone()).isEqualTo("Cochabamba");
    }

    @Test
    void distributorRoleCanRead() {
        PageRequest pageable = PageRequest.of(0, 20);
        when(distributors.searchAdmin("", true, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        assertThat(service.search("DISTRIBUTOR", null, "", 0, 20).getTotalElements()).isZero();
    }

    @Test
    void nonAdminCannotListInactiveDistributors() {
        assertThatThrownBy(() -> service.search("APPROVER", false, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void customerHasNoAccess() {
        assertThatThrownBy(() -> service.search("CUSTOMER", null, "", 0, 20))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static RegionalDistributorEntity distributor() {
        RegionalDistributorEntity distributor = mock(RegionalDistributorEntity.class);
        when(distributor.getId()).thenReturn(1L);
        when(distributor.getName()).thenReturn("Distribuidora Demo");
        when(distributor.getZone()).thenReturn("Cochabamba");
        when(distributor.isActive()).thenReturn(true);
        return distributor;
    }
}

package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.ReservationSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.ReservationEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Estado efectivo de una reserva y validacion del filtro (spec 4.4). */
@ExtendWith(MockitoExtension.class)
class ReservationServiceImplTest {

    @Mock
    private ReservationRepository reservations;

    @Mock
    private CustomerRepository customers;

    @Mock
    private MasterProductRepository products;

    private ReservationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ReservationServiceImpl(reservations, customers, products);
    }

    @Test
    void expiredPendingIsReportedAsExpired() {
        ReservationEntity reservation = ReservationEntity.pending(
                1L, 10L, 7L, 2, Instant.now().minus(1, ChronoUnit.HOURS));
        CustomerEntity customer = customer(10L, "Tienda Sur");
        MasterProductEntity product = product(7L, "IMP-7", "Filtro");
        PageRequest pageable = PageRequest.of(0, 20);
        when(reservations.search("PENDING", null, pageable))
                .thenReturn(new PageImpl<>(List.of(reservation), pageable, 1));
        when(customers.findAllById(List.of(10L))).thenReturn(List.of(customer));
        when(products.findAllById(List.of(7L))).thenReturn(List.of(product));

        Page<ReservationSummary> result = service.list("PENDING", null, 0, 20);

        ReservationSummary summary = result.getContent().getFirst();
        assertThat(summary.status()).isEqualTo("PENDING");
        assertThat(summary.effectiveStatus()).isEqualTo("EXPIRED");
        assertThat(summary.customerName()).isEqualTo("Tienda Sur");
        assertThat(summary.internalCode()).isEqualTo("IMP-7");
        assertThat(summary.description()).isEqualTo("Filtro");
    }

    @Test
    void confirmedPastExpiryStaysConfirmed() {
        ReservationEntity reservation = ReservationEntity.pending(
                1L, 10L, 7L, 3, Instant.now().minus(2, ChronoUnit.DAYS));
        reservation.confirm();
        CustomerEntity customer = customer(10L, "Tienda Sur");
        MasterProductEntity product = product(7L, "IMP-7", "Filtro");
        PageRequest pageable = PageRequest.of(0, 20);
        when(reservations.search(null, null, pageable))
                .thenReturn(new PageImpl<>(List.of(reservation), pageable, 1));
        when(customers.findAllById(List.of(10L))).thenReturn(List.of(customer));
        when(products.findAllById(List.of(7L))).thenReturn(List.of(product));

        Page<ReservationSummary> result = service.list(null, null, 0, 20);

        assertThat(result.getContent().getFirst().effectiveStatus()).isEqualTo("CONFIRMED");
    }

    @Test
    void invalidStatusThrows422() {
        assertThatThrownBy(() -> service.list("BOGUS", null, 0, 20))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("status");

        verifyNoInteractions(reservations);
    }

    private static CustomerEntity customer(Long id, String ownerName) {
        CustomerEntity customer = mock(CustomerEntity.class);
        lenient().when(customer.getId()).thenReturn(id);
        lenient().when(customer.getOwnerName()).thenReturn(ownerName);
        return customer;
    }

    private static MasterProductEntity product(Long id, String code, String description) {
        MasterProductEntity product = mock(MasterProductEntity.class);
        lenient().when(product.getId()).thenReturn(id);
        lenient().when(product.getInternalCode()).thenReturn(code);
        lenient().when(product.getDescription()).thenReturn(description);
        return product;
    }
}

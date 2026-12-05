package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.SampleCreateRequest;
import com.importadora.repuestos.dto.SampleSummary;
import com.importadora.repuestos.entity.CustomerEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.SampleEntity;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.CustomerRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.SampleRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Ciclo CONSIGNMENT -> SOLD | RETURNED, sin base de datos. */
@ExtendWith(MockitoExtension.class)
class SampleServiceImplTest {

    @Mock
    private SampleRepository samples;

    @Mock
    private CustomerRepository customers;

    @Mock
    private MasterProductRepository products;

    private SampleServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new SampleServiceImpl(
                samples, customers, products,
                new SampleSummaryAssembler(customers, products));
    }

    @Test
    void createsConsignmentDeliveredNow() {
        CustomerEntity customer = customer();
        MasterProductEntity product = product();
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(products.findById(2L)).thenReturn(Optional.of(product));
        when(samples.save(any(SampleEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SampleSummary summary = service.create(new SampleCreateRequest(1L, 2L, 3));

        assertThat(summary.status()).isEqualTo("CONSIGNMENT");
        assertThat(summary.quantity()).isEqualTo(3);
        assertThat(summary.deliveredAt()).isNotNull();
        assertThat(summary.returnedAt()).isNull();
        assertThat(summary.customerName()).isEqualTo("Tienda Demo");
        assertThat(summary.internalCode()).isEqualTo("IMP-1");
    }

    @Test
    void sellsClosesConsignment() {
        SampleEntity sample = SampleEntity.consignment(1L, 2L, 1);
        CustomerEntity customer = customerName();
        MasterProductEntity product = productView();
        when(samples.findById(5L)).thenReturn(Optional.of(sample));
        when(samples.save(any(SampleEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(products.findById(2L)).thenReturn(Optional.of(product));

        SampleSummary summary = service.sell(5L);

        assertThat(summary.status()).isEqualTo("SOLD");
        assertThat(summary.returnedAt()).isNull();
    }

    @Test
    void giveBackRecordsReturnDate() {
        SampleEntity sample = SampleEntity.consignment(1L, 2L, 2);
        CustomerEntity customer = customerName();
        MasterProductEntity product = productView();
        when(samples.findById(5L)).thenReturn(Optional.of(sample));
        when(samples.save(any(SampleEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(customers.findById(1L)).thenReturn(Optional.of(customer));
        when(products.findById(2L)).thenReturn(Optional.of(product));

        SampleSummary summary = service.giveBack(5L);

        assertThat(summary.status()).isEqualTo("RETURNED");
        assertThat(summary.returnedAt()).isNotNull();
    }

    @Test
    void cannotDecideTwice() {
        SampleEntity sample = SampleEntity.consignment(1L, 2L, 1);
        sample.sell();
        when(samples.findById(5L)).thenReturn(Optional.of(sample));

        assertThatThrownBy(() -> service.giveBack(5L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("ya fue");
    }

    @Test
    void rejectsZeroQuantity() {
        assertThatThrownBy(() -> service.create(new SampleCreateRequest(1L, 2L, 0)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cantidad");
    }

    private static CustomerEntity customer() {
        CustomerEntity customer = customerName();
        when(customer.getId()).thenReturn(1L);
        return customer;
    }

    private static CustomerEntity customerName() {
        CustomerEntity customer = mock(CustomerEntity.class);
        when(customer.getOwnerName()).thenReturn("Tienda Demo");
        return customer;
    }

    private static MasterProductEntity product() {
        MasterProductEntity product = productView();
        when(product.getId()).thenReturn(2L);
        return product;
    }

    private static MasterProductEntity productView() {
        MasterProductEntity product = mock(MasterProductEntity.class);
        when(product.getInternalCode()).thenReturn("IMP-1");
        when(product.getDescription()).thenReturn("Filtro de aceite");
        return product;
    }
}

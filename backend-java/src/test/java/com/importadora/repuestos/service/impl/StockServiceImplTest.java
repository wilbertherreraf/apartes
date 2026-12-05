package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.dto.StockAdjustmentRequest;
import com.importadora.repuestos.dto.StockSummary;
import com.importadora.repuestos.entity.InventoryMovementEntity;
import com.importadora.repuestos.entity.MasterProductEntity;
import com.importadora.repuestos.entity.RegionalDistributorEntity;
import com.importadora.repuestos.entity.StockEntity;
import com.importadora.repuestos.entity.UserEntity;
import com.importadora.repuestos.exception.BadRequestException;
import com.importadora.repuestos.exception.BusinessRuleException;
import com.importadora.repuestos.repository.InventoryMovementRepository;
import com.importadora.repuestos.repository.MasterProductRepository;
import com.importadora.repuestos.repository.RegionalDistributorRepository;
import com.importadora.repuestos.repository.ReservationRepository;
import com.importadora.repuestos.repository.StockRepository;
import com.importadora.repuestos.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Ajustes atomicos, calculo de disponibilidad y ocultamiento de precios. */
@ExtendWith(MockitoExtension.class)
class StockServiceImplTest {

    @Mock
    private StockRepository stock;

    @Mock
    private InventoryMovementRepository movements;

    @Mock
    private ReservationRepository reservations;

    @Mock
    private MasterProductRepository products;

    @Mock
    private RegionalDistributorRepository distributors;

    @Mock
    private UserRepository users;

    @Mock
    private PricingLookup pricing;

    private StockServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new StockServiceImpl(
                stock, movements, reservations, products, distributors, users, pricing);
    }

    @Test
    void negativeDeltaGreaterThanQuantityThrows422() {
        StockEntity row = StockEntity.of(1L, "MAIN_STORE", null, 5, 0);
        when(stock.findRow(1L, "MAIN_STORE", null)).thenReturn(Optional.of(row));
        when(stock.addQuantity(any(), eq(-10), any())).thenReturn(0);

        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", null, -10, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("insuficiente");

        verify(stock, never()).save(any(StockEntity.class));
        verify(movements, never()).save(any(InventoryMovementEntity.class));
    }

    @Test
    void positiveAdjustmentOnMissingRowCreatesEntry() {
        MasterProductEntity product = product(1L, "IMP-1", "Filtro");
        when(stock.findRow(1L, "MAIN_STORE", null)).thenReturn(Optional.empty());
        when(stock.save(any(StockEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(movements.save(any(InventoryMovementEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(reservations.sumActiveByProduct(eq(1L), any())).thenReturn(0);
        when(pricing.forProduct(1L))
                .thenReturn(new PricingLookup.PriceInfo(
                        new BigDecimal("12.00"), new BigDecimal("8.0000")));

        StockSummary summary = service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", null, 4, 2, " ingreso "));

        ArgumentCaptor<StockEntity> stockCaptor = ArgumentCaptor.forClass(StockEntity.class);
        verify(stock).save(stockCaptor.capture());
        assertThat(stockCaptor.getValue().getQuantity()).isEqualTo(4);
        assertThat(stockCaptor.getValue().getMinQuantity()).isEqualTo(2);

        ArgumentCaptor<InventoryMovementEntity> movementCaptor =
                ArgumentCaptor.forClass(InventoryMovementEntity.class);
        verify(movements).save(movementCaptor.capture());
        InventoryMovementEntity movement = movementCaptor.getValue();
        assertThat(movement.getMovementType()).isEqualTo("ENTRY");
        assertThat(movement.getQuantity()).isEqualTo(4);
        assertThat(movement.getReferenceId()).isNull();
        assertThat(movement.getNote()).isEqualTo("ingreso");
        assertThat(movement.getDistributorId()).isNull();

        assertThat(summary.quantity()).isEqualTo(4);
        assertThat(summary.minQuantity()).isEqualTo(2);
        assertThat(summary.internalCode()).isEqualTo("IMP-1");
        assertThat(summary.unitPrice()).isEqualByComparingTo("12.00");
    }

    @Test
    void regionalDistributorRequiresDistributor() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "REGIONAL_DISTRIBUTOR", null, 5, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void mainStoreRejectsDistributorId() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", 7L, 5, null, null)))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void zeroDeltaThrows422() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", null, 0, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("delta");
    }

    @Test
    void missingProductIdThrows422() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(null, "MAIN_STORE", null, 5, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("productId");

        verifyNoInteractions(stock);
    }

    @Test
    void missingQuantityDeltaThrows422() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", null, null, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("quantityDelta");

        verifyNoInteractions(stock);
    }

    @Test
    void negativeMinQuantityThrows422() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", null, 5, -1, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("minQuantity");

        verifyNoInteractions(stock);
    }

    @Test
    void invalidLocationTypeThrows400() {
        assertThatThrownBy(() -> service.adjust(
                new StockAdjustmentRequest(1L, "BODEGA", null, 5, null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("locationType");

        verifyNoInteractions(stock);
    }

    /**
     * Regresion de R12: tras el UPDATE atomico se lee la cantidad real y la
     * entidad precargada no se guarda (eso perderia incrementos concurrentes).
     */
    @Test
    void adjustReturnsPostUpdateQuantityWithoutSavingTheEntity() {
        StockEntity row = mock(StockEntity.class);
        when(row.getId()).thenReturn(42L);
        when(row.getQuantity()).thenReturn(10);
        when(row.getLocationType()).thenReturn("MAIN_STORE");
        when(row.getProductId()).thenReturn(1L);
        when(stock.findRow(1L, "MAIN_STORE", null)).thenReturn(Optional.of(row));
        when(stock.addQuantity(eq(42L), eq(5), any())).thenReturn(1);
        when(stock.updateMinQuantity(eq(42L), eq(3), any())).thenReturn(1);
        when(stock.findQuantityById(42L)).thenReturn(Optional.of(15));
        when(reservations.sumActiveByProduct(eq(1L), any())).thenReturn(0);

        StockSummary summary = service.adjust(
                new StockAdjustmentRequest(1L, "MAIN_STORE", null, 5, 3, null));

        assertThat(summary.quantity()).isEqualTo(15);
        assertThat(summary.minQuantity()).isEqualTo(3);
        verify(stock, never()).save(any(StockEntity.class));
    }

    @Test
    void listClampsAvailableAtZero() {
        StockEntity row = StockEntity.of(1L, "MAIN_STORE", null, 3, 2);
        MasterProductEntity product = product(1L, "IMP-1", "Filtro");
        PageRequest pageable = PageRequest.of(0, 20);
        when(stock.search(eq(""), isNull(), isNull(), eq(false), any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(row), pageable, 1));
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product));
        when(reservations.sumActiveByProduct(eq(1L), any())).thenReturn(5);
        when(pricing.forProducts(List.of(1L))).thenReturn(Map.of());

        Page<StockSummary> result = service.list(null, null, null, null, 0, 20);

        StockSummary rowSummary = result.getContent().getFirst();
        assertThat(rowSummary.available()).isZero();
        assertThat(rowSummary.reserved()).isEqualTo(5);
        assertThat(rowSummary.lowStock()).isTrue();
    }

    @Test
    void distributorListHasNoPricing() {
        UserEntity user = mock(UserEntity.class);
        lenient().when(user.getDistributorId()).thenReturn(7L);
        when(users.findById(9L)).thenReturn(Optional.of(user));

        StockEntity row = StockEntity.of(1L, "REGIONAL_DISTRIBUTOR", 7L, 10, 0);
        MasterProductEntity product = product(1L, "IMP-1", "Filtro");
        RegionalDistributorEntity distributor = distributor(7L, "Distribuidora Norte");
        PageRequest pageable = PageRequest.of(0, 20);
        when(stock.search(eq(""), eq("REGIONAL_DISTRIBUTOR"), eq(7L), eq(false), any(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(row), pageable, 1));
        when(products.findAllById(List.of(1L))).thenReturn(List.of(product));
        when(distributors.findAllById(any())).thenReturn(List.of(distributor));
        when(reservations.sumActiveByProduct(eq(1L), any())).thenReturn(0);

        Page<StockSummary> result = service.listForDistributor(9L, 0, 20);

        StockSummary summary = result.getContent().getFirst();
        assertThat(summary.distributorName()).isEqualTo("Distribuidora Norte");
        assertThat(summary.unitCost()).isNull();
        assertThat(summary.unitPrice()).isNull();
    }

    private static MasterProductEntity product(Long id, String code, String description) {
        MasterProductEntity product = mock(MasterProductEntity.class);
        lenient().when(product.getId()).thenReturn(id);
        lenient().when(product.getInternalCode()).thenReturn(code);
        lenient().when(product.getDescription()).thenReturn(description);
        lenient().when(product.getBrand()).thenReturn("Mann");
        return product;
    }

    private static RegionalDistributorEntity distributor(Long id, String name) {
        RegionalDistributorEntity distributor = mock(RegionalDistributorEntity.class);
        lenient().when(distributor.getId()).thenReturn(id);
        lenient().when(distributor.getName()).thenReturn(name);
        return distributor;
    }
}

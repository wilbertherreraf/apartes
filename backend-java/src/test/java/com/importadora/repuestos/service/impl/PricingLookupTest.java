package com.importadora.repuestos.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.importadora.repuestos.entity.ImportDocumentEntity;
import com.importadora.repuestos.entity.SupplierReferenceEntity;
import com.importadora.repuestos.repository.ImportDocumentRepository;
import com.importadora.repuestos.repository.SupplierReferenceRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

/** Precio de venta y costo unitario en Bs de la referencia vigente de cada producto. */
@ExtendWith(MockitoExtension.class)
class PricingLookupTest {

    @Mock
    private SupplierReferenceRepository references;

    @Mock
    private ImportDocumentRepository documents;

    private PricingLookup lookup;

    @BeforeEach
    void setUp() {
        lookup = new PricingLookup(references, documents);
    }

    @Test
    void bobCostDoesNotUseExchangeRate() {
        when(references.findByProductIdAndIsCurrentTrue(1L))
                .thenReturn(Optional.of(reference(1L, "56.70", "BOB", "68.04", 10L)));
        when(documents.findById(10L))
                .thenReturn(Optional.of(document(10L, "6.96")));

        PricingLookup.PriceInfo info = lookup.forProduct(1L);

        assertThat(info).isNotNull();
        assertThat(info.salePriceBs()).isEqualByComparingTo("68.04");
        assertThat(info.unitCostBs()).isEqualByComparingTo("56.70");
    }

    @Test
    void usdCostMultipliesExchangeRate() {
        when(references.findByProductIdAndIsCurrentTrue(1L))
                .thenReturn(Optional.of(reference(1L, "10", "USD", "83.52", 10L)));
        when(documents.findById(10L))
                .thenReturn(Optional.of(document(10L, "6.96")));

        PricingLookup.PriceInfo info = lookup.forProduct(1L);

        assertThat(info).isNotNull();
        assertThat(info.salePriceBs()).isEqualByComparingTo("83.52");
        assertThat(info.unitCostBs()).isEqualByComparingTo("69.60");
        assertThat(info.unitCostBs().scale()).isEqualTo(4);
    }

    @Test
    void missingCurrentReferenceReturnsNull() {
        when(references.findByProductIdAndIsCurrentTrue(1L)).thenReturn(Optional.empty());

        assertThat(lookup.forProduct(1L)).isNull();
        verifyNoInteractions(documents);
    }

    @Test
    void forProductsReturnsOnlyProductsWithCurrentReference() {
        SupplierReferenceEntity bob = reference(1L, "56.70", "BOB", "68.04", 10L);
        SupplierReferenceEntity usd = reference(2L, "10", "USD", "83.52", 11L);
        when(references.findByProductIdInAndIsCurrentTrue(List.of(1L, 2L, 3L)))
                .thenReturn(List.of(bob, usd));
        when(documents.findAllById(Set.of(10L, 11L)))
                .thenReturn(List.of(document(10L, "6.96"), document(11L, "6.96")));

        Map<Long, PricingLookup.PriceInfo> prices = lookup.forProducts(List.of(1L, 2L, 3L));

        assertThat(prices).containsOnlyKeys(1L, 2L);
        assertThat(prices.get(1L).salePriceBs()).isEqualByComparingTo("68.04");
        assertThat(prices.get(1L).unitCostBs()).isEqualByComparingTo("56.70");
        assertThat(prices.get(2L).salePriceBs()).isEqualByComparingTo("83.52");
        assertThat(prices.get(2L).unitCostBs()).isEqualByComparingTo("69.60");
        verify(references).findByProductIdInAndIsCurrentTrue(List.of(1L, 2L, 3L));
        verify(documents).findAllById(Set.of(10L, 11L));
    }

    @Test
    void forProductsWithoutReferencesReturnsEmptyMap() {
        when(references.findByProductIdInAndIsCurrentTrue(List.of(1L)))
                .thenReturn(List.of());

        assertThat(lookup.forProducts(List.of(1L))).isEmpty();
        verifyNoInteractions(documents);
    }

    private SupplierReferenceEntity reference(
            Long productId, String cost, String currency, String salePrice, Long documentId) {
        return new SupplierReferenceEntity(
                documentId, productId, "SUP-" + productId,
                new BigDecimal(cost), currency, 1, new BigDecimal(salePrice));
    }

    private ImportDocumentEntity document(Long id, String exchangeRate) {
        ImportDocumentEntity document = ImportDocumentEntity.staging(
                1L, 1L, "import.xlsx", BigDecimal.ZERO, new BigDecimal(exchangeRate),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null);
        ReflectionTestUtils.setField(document, "id", id);
        return document;
    }
}

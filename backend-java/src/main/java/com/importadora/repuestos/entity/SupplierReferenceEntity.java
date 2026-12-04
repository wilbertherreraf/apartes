package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "supplier_references")
public class SupplierReferenceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "supplier_code", nullable = false)
    private String supplierCode;

    @Column(name = "cost_original", nullable = false)
    private BigDecimal costOriginal;

    /** Moneda de cost_original: USD | BOB. */
    @Column(name = "cost_currency", nullable = false)
    private String costCurrency = "USD";

    @Column(name = "pieces_per_bundle", nullable = false)
    private int piecesPerBundle;

    @Column(name = "sale_price_bs", nullable = false)
    private BigDecimal salePriceBs;

    @Column(name = "is_current", nullable = false)
    private boolean isCurrent;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected SupplierReferenceEntity() {
    }

    public SupplierReferenceEntity(
            Long documentId,
            Long productId,
            String supplierCode,
            BigDecimal costOriginal,
            String costCurrency,
            int piecesPerBundle,
            BigDecimal salePriceBs) {
        this.documentId = documentId;
        this.productId = productId;
        this.supplierCode = supplierCode;
        this.costOriginal = costOriginal;
        this.costCurrency = costCurrency;
        this.piecesPerBundle = piecesPerBundle;
        this.salePriceBs = salePriceBs;
        this.isCurrent = true;
        this.createdAt = Instant.now();
    }

    public void markNotCurrent() {
        this.isCurrent = false;
    }

    public Long getId() {
        return id;
    }

    public Long getDocumentId() {
        return documentId;
    }

    public Long getProductId() {
        return productId;
    }

    public BigDecimal getSalePriceBs() {
        return salePriceBs;
    }

    public BigDecimal getCostOriginal() {
        return costOriginal;
    }

    public String getCostCurrency() {
        return costCurrency;
    }

    public boolean isCurrent() {
        return isCurrent;
    }
}

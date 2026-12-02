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
@Table(name = "price_history")
public class PriceHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "supplier_reference_id", nullable = false)
    private Long supplierReferenceId;

    @Column(name = "old_sale_price_bs")
    private BigDecimal oldSalePriceBs;

    @Column(name = "new_sale_price_bs", nullable = false)
    private BigDecimal newSalePriceBs;

    @Column(name = "changed_by")
    private Long changedBy;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt = Instant.now();

    protected PriceHistoryEntity() {
    }

    public PriceHistoryEntity(
            Long supplierReferenceId,
            BigDecimal oldSalePriceBs,
            BigDecimal newSalePriceBs,
            Long changedBy) {
        this.supplierReferenceId = supplierReferenceId;
        this.oldSalePriceBs = oldSalePriceBs;
        this.newSalePriceBs = newSalePriceBs;
        this.changedBy = changedBy;
        this.changedAt = Instant.now();
    }
}

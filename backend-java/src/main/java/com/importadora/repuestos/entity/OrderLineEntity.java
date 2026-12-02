package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "order_lines")
public class OrderLineEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "unit_price_bs", nullable = false)
    private BigDecimal unitPriceBs;

    /** Columna generada por PostgreSQL: nunca se escribe desde JPA. */
    @Column(name = "line_total_bs", insertable = false, updatable = false)
    private BigDecimal lineTotalBs;

    protected OrderLineEntity() {
    }

    public OrderLineEntity(Long orderId, Long productId, int quantity, BigDecimal unitPriceBs) {
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
        this.unitPriceBs = unitPriceBs;
    }

    public Long getProductId() {
        return productId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitPriceBs() {
        return unitPriceBs;
    }

    public BigDecimal getLineTotalBs() {
        return lineTotalBs == null
                ? unitPriceBs.multiply(BigDecimal.valueOf(quantity))
                : lineTotalBs;
    }
}

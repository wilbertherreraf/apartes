package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Existencia fisica por producto y ubicacion. `min_quantity = 0` significa
 * "sin alerta de bajo stock". El trigger de V1 mantiene `updated_at` en UPDATE.
 */
@Entity
@Table(name = "stock")
public class StockEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    /** MAIN_STORE | REGIONAL_DISTRIBUTOR | IN_TRANSIT */
    @Column(name = "location_type", nullable = false)
    private String locationType;

    @Column(name = "distributor_id")
    private Long distributorId;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "min_quantity", nullable = false)
    private int minQuantity;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected StockEntity() {
    }

    public static StockEntity of(
            Long productId,
            String locationType,
            Long distributorId,
            int quantity,
            int minQuantity) {
        StockEntity stock = new StockEntity();
        stock.productId = productId;
        stock.locationType = locationType;
        stock.distributorId = distributorId;
        stock.quantity = quantity;
        stock.minQuantity = minQuantity;
        stock.updatedAt = Instant.now();
        return stock;
    }

    public void addQuantity(int delta) {
        this.quantity += delta;
        this.updatedAt = Instant.now();
    }

    public void setMinQuantity(int minQuantity) {
        this.minQuantity = minQuantity;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getProductId() {
        return productId;
    }

    public String getLocationType() {
        return locationType;
    }

    public Long getDistributorId() {
        return distributorId;
    }

    public int getQuantity() {
        return quantity;
    }

    public int getMinQuantity() {
        return minQuantity;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

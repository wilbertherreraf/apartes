package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Muestra entregada en consignacion. Ciclo cerrado:
 * CONSIGNMENT -> SOLD | RETURNED (nunca vuelve atras).
 */
@Entity
@Table(name = "samples")
public class SampleEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "distributor_id")
    private Long distributorId;

    @Column(nullable = false)
    private int quantity;

    /** CONSIGNMENT | SOLD | RETURNED */
    @Column(nullable = false)
    private String status;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "returned_at")
    private Instant returnedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SampleEntity() {
    }

    public static SampleEntity consignment(Long customerId, Long productId, int quantity) {
        SampleEntity sample = new SampleEntity();
        sample.customerId = customerId;
        sample.productId = productId;
        sample.quantity = quantity;
        sample.status = "CONSIGNMENT";
        sample.deliveredAt = Instant.now();
        sample.createdAt = sample.deliveredAt;
        sample.updatedAt = sample.deliveredAt;
        return sample;
    }

    public void sell() {
        this.status = "SOLD";
        this.updatedAt = Instant.now();
    }

    public void giveBack() {
        this.status = "RETURNED";
        this.returnedAt = Instant.now();
        this.updatedAt = this.returnedAt;
    }

    public boolean isConsignment() {
        return "CONSIGNMENT".equals(status);
    }

    public Long getId() {
        return id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public Long getProductId() {
        return productId;
    }

    public int getQuantity() {
        return quantity;
    }

    public String getStatus() {
        return status;
    }

    public Instant getDeliveredAt() {
        return deliveredAt;
    }

    public Instant getReturnedAt() {
        return returnedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

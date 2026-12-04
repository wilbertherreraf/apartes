package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Reserva de stock generada por un pedido de un SKU controlado. Ciclo:
 * PENDING -> CONFIRMED -> FULFILLED, o CANCELLED antes de entregar.
 * `EXPIRED` se interpreta de forma lazy (`expires_at` vencido), no se persiste.
 */
@Entity
@Table(name = "reservations")
public class ReservationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false)
    private int quantity;

    /** PENDING | CONFIRMED | EXPIRED | CANCELLED | FULFILLED */
    @Column(nullable = false)
    private String status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected ReservationEntity() {
    }

    public static ReservationEntity pending(
            Long orderId,
            Long customerId,
            Long productId,
            int quantity,
            Instant expiresAt) {
        ReservationEntity reservation = new ReservationEntity();
        reservation.orderId = orderId;
        reservation.customerId = customerId;
        reservation.productId = productId;
        reservation.quantity = quantity;
        reservation.status = "PENDING";
        reservation.expiresAt = expiresAt;
        reservation.createdAt = Instant.now();
        reservation.updatedAt = Instant.now();
        return reservation;
    }

    public void confirm() {
        this.status = "CONFIRMED";
        this.updatedAt = Instant.now();
    }

    public void fulfill() {
        this.status = "FULFILLED";
        this.updatedAt = Instant.now();
    }

    public void cancel() {
        this.status = "CANCELLED";
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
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

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

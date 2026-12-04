package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Bitacora de entradas y salidas de stock. `reference_id` apunta al pedido
 * cuando el movimiento lo genera una entrega o devolucion.
 */
@Entity
@Table(name = "inventory_movements")
public class InventoryMovementEntity {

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

    /** ENTRY | EXIT | REENTRY | TRANSFER */
    @Column(name = "movement_type", nullable = false)
    private String movementType;

    @Column(nullable = false)
    private int quantity;

    @Column(name = "reference_id")
    private Long referenceId;

    /** Motivo del ajuste manual; null en movimientos generados por pedidos. */
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected InventoryMovementEntity() {
    }

    public static InventoryMovementEntity of(
            Long productId,
            String locationType,
            Long distributorId,
            String movementType,
            int quantity,
            Long referenceId,
            String note) {
        InventoryMovementEntity movement = new InventoryMovementEntity();
        movement.productId = productId;
        movement.locationType = locationType;
        movement.distributorId = distributorId;
        movement.movementType = movementType;
        movement.quantity = quantity;
        movement.referenceId = referenceId;
        movement.note = note;
        movement.createdAt = Instant.now();
        return movement;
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

    public String getMovementType() {
        return movementType;
    }

    public int getQuantity() {
        return quantity;
    }

    public Long getReferenceId() {
        return referenceId;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

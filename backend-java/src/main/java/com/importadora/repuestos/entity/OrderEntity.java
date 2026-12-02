package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "distributor_id")
    private Long distributorId;

    /** SALE | CREDIT | SAMPLE */
    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private String status;

    /** Facturacion fuera de la app: solo referencia opcional. */
    @Column(name = "reference_factura_externa")
    private String referenceFacturaExterna;

    /** Idempotencia de sincronizacion offline. */
    @Column(name = "client_uuid", unique = true)
    private UUID clientUuid;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected OrderEntity() {
    }

    public static OrderEntity pending(Long customerId, String type, UUID clientUuid) {
        OrderEntity order = new OrderEntity();
        order.customerId = customerId;
        order.type = type;
        order.status = "PENDING";
        order.clientUuid = clientUuid;
        order.createdAt = Instant.now();
        order.updatedAt = Instant.now();
        return order;
    }

    public void confirm() {
        this.status = "CONFIRMED";
        this.updatedAt = Instant.now();
    }

    public void cancel() {
        this.status = "CANCELLED";
        this.updatedAt = Instant.now();
    }

    /** Entrega al cliente con PIN verificado; escribe su custody_log aparte. */
    public void deliver() {
        this.status = "DELIVERED";
        this.updatedAt = Instant.now();
    }

    /** Devolución de un pedido ya entregado: la venta queda anulada. */
    public void markReturned() {
        this.status = "CANCELLED";
        this.updatedAt = Instant.now();
    }

    /** Asignacion manual del ADMIN; no cambia el estado del pedido. */
    public void assignDistributor(Long distributorId) {
        this.distributorId = distributorId;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public Long getDistributorId() {
        return distributorId;
    }

    public String getType() {
        return type;
    }

    public String getStatus() {
        return status;
    }

    public UUID getClientUuid() {
        return clientUuid;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

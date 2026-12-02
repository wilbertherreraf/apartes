package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Registro de custodia de un pedido: quién lo entregó y si el PIN del cliente
 * quedó verificado. Solo se escribe, nunca se edita (AGENTS.md §7).
 */
@Entity
@Table(name = "custody_logs")
public class CustodyLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "distributor_id", nullable = false)
    private Long distributorId;

    /** DELIVERY | COLLECTION | RETURN */
    @Column(nullable = false)
    private String action;

    @Column(name = "pin_verified", nullable = false)
    private boolean pinVerified;

    @Column(name = "logged_at", nullable = false)
    private Instant loggedAt;

    protected CustodyLogEntity() {
    }

    public static CustodyLogEntity delivery(
            Long orderId, Long distributorId, boolean pinVerified) {
        return write(orderId, distributorId, "DELIVERY", pinVerified);
    }

    public static CustodyLogEntity returned(
            Long orderId, Long distributorId, boolean pinVerified) {
        return write(orderId, distributorId, "RETURN", pinVerified);
    }

    private static CustodyLogEntity write(
            Long orderId, Long distributorId, String action, boolean pinVerified) {
        CustodyLogEntity log = new CustodyLogEntity();
        log.orderId = orderId;
        log.distributorId = distributorId;
        log.action = action;
        log.pinVerified = pinVerified;
        log.loggedAt = Instant.now();
        return log;
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
    }

    public Long getDistributorId() {
        return distributorId;
    }

    public String getAction() {
        return action;
    }

    public boolean isPinVerified() {
        return pinVerified;
    }

    public Instant getLoggedAt() {
        return loggedAt;
    }
}

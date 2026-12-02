package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Solicitud de credito de un pedido CREDIT. Se decide a mano (APPROVER):
 * PENDING -> APPROVED (approved_by + approval_date) o REJECTED (motivo).
 * El CHECK de la tabla exige esas combinaciones exactas.
 */
@Entity
@Table(name = "credit_requests")
public class CreditRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false, unique = true)
    private Long orderId;

    /** PENDING | APPROVED | REJECTED */
    @Column(nullable = false)
    private String status;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approval_date")
    private Instant approvalDate;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected CreditRequestEntity() {
    }

    public static CreditRequestEntity pending(Long orderId) {
        CreditRequestEntity request = new CreditRequestEntity();
        request.orderId = orderId;
        request.status = "PENDING";
        request.createdAt = Instant.now();
        request.updatedAt = Instant.now();
        return request;
    }

    public void approve(Long userId, Instant when) {
        this.status = "APPROVED";
        this.approvedBy = userId;
        this.approvalDate = when;
        this.rejectionReason = null;
        this.updatedAt = when;
    }

    public void reject(String reason) {
        this.status = "REJECTED";
        this.rejectionReason = reason;
        this.approvedBy = null;
        this.approvalDate = null;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getOrderId() {
        return orderId;
    }

    public String getStatus() {
        return status;
    }

    public Long getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovalDate() {
        return approvalDate;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

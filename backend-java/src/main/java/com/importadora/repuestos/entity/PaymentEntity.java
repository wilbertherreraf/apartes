package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Pago recibido de un cliente. La anulacion es logica (`voided`): conserva
 * trazabilidad y no existe borrado fisico.
 */
@Entity
@Table(name = "payments")
public class PaymentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "amount_bs", nullable = false)
    private BigDecimal amountBs;

    /** CASH | QR | TRANSFER */
    @Column(nullable = false)
    private String method;

    @Column(name = "received_by_distributor_id")
    private Long receivedByDistributorId;

    @Column(name = "payment_date", nullable = false)
    private Instant paymentDate;

    private String reference;

    @Column(nullable = false)
    private boolean voided;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PaymentEntity() {
    }

    public static PaymentEntity register(
            Long customerId,
            Long orderId,
            BigDecimal amountBs,
            String method,
            String reference,
            Instant paymentDate) {
        PaymentEntity payment = new PaymentEntity();
        payment.customerId = customerId;
        payment.orderId = orderId;
        payment.amountBs = amountBs;
        payment.method = method;
        payment.reference = reference;
        payment.paymentDate = paymentDate;
        payment.voided = false;
        payment.createdAt = Instant.now();
        return payment;
    }

    public void update(
            Long orderId,
            BigDecimal amountBs,
            String method,
            String reference,
            Instant paymentDate) {
        this.orderId = orderId;
        this.amountBs = amountBs;
        this.method = method;
        this.reference = reference;
        this.paymentDate = paymentDate;
    }

    /** Anulacion logica: conserva el registro para auditoria. */
    public void voidIt() {
        this.voided = true;
    }

    public Long getId() {
        return id;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public Long getOrderId() {
        return orderId;
    }

    public BigDecimal getAmountBs() {
        return amountBs;
    }

    public String getMethod() {
        return method;
    }

    public Long getReceivedByDistributorId() {
        return receivedByDistributorId;
    }

    public Instant getPaymentDate() {
        return paymentDate;
    }

    public String getReference() {
        return reference;
    }

    public boolean isVoided() {
        return voided;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

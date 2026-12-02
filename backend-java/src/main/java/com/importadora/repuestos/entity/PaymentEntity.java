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
 * Pago recibido de un cliente. Solo registro: NO altera customers.current_balance
 * (el saldo sigue siendo informativo y manual, AGENTS.md §4).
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

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PaymentEntity() {
    }

    public static PaymentEntity register(
            Long customerId,
            Long orderId,
            BigDecimal amountBs,
            String method,
            String reference) {
        PaymentEntity payment = new PaymentEntity();
        payment.customerId = customerId;
        payment.orderId = orderId;
        payment.amountBs = amountBs;
        payment.method = method;
        payment.reference = reference;
        payment.paymentDate = Instant.now();
        payment.createdAt = payment.paymentDate;
        return payment;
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

    public Instant getPaymentDate() {
        return paymentDate;
    }

    public String getReference() {
        return reference;
    }
}

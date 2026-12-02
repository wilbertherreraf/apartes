package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Datos de cliente que necesita el panel: nombre, contacto, limite y saldo informativos. */
@Entity
@Table(name = "customers")
public class CustomerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String phone;

    @Column(name = "informative_credit_limit", nullable = false)
    private BigDecimal informativeCreditLimit;

    @Column(name = "current_balance", nullable = false)
    private BigDecimal currentBalance;

    /** PIN de 4-6 digitos, BCrypt. Se valida al entregar un pedido. */
    @Column(name = "pin_hash", nullable = false)
    private String pinHash;

    @Column(nullable = false)
    private boolean active;

    protected CustomerEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public BigDecimal getInformativeCreditLimit() {
        return informativeCreditLimit;
    }

    public BigDecimal getCurrentBalance() {
        return currentBalance;
    }

    public String getPinHash() {
        return pinHash;
    }

    public boolean isActive() {
        return active;
    }
}

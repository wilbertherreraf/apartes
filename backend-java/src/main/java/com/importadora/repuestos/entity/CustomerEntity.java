package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Cliente de la importadora. `owner_name` es el nombre del propietario que usa
 * el ABM; `current_balance` lo recalcula el servicio de cobros (persistido).
 */
@Entity
@Table(name = "customers")
public class CustomerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_name", nullable = false)
    private String ownerName;

    /** Zona del cliente; opcional, vacio se guarda como NULL. */
    private String zone;

    private String phone;

    private String carnet;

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

    public static CustomerEntity create(
            String ownerName,
            String zone,
            String phone,
            String carnet,
            BigDecimal informativeCreditLimit,
            String pinHash,
            boolean active) {
        CustomerEntity customer = new CustomerEntity();
        customer.ownerName = ownerName;
        customer.zone = zone;
        customer.phone = phone;
        customer.carnet = carnet;
        customer.informativeCreditLimit = informativeCreditLimit;
        customer.currentBalance = BigDecimal.ZERO;
        customer.pinHash = pinHash;
        customer.active = active;
        return customer;
    }

    public void update(
            String ownerName,
            String zone,
            String phone,
            String carnet,
            BigDecimal informativeCreditLimit,
            boolean active) {
        this.ownerName = ownerName;
        this.zone = zone;
        this.phone = phone;
        this.carnet = carnet;
        this.informativeCreditLimit = informativeCreditLimit;
        this.active = active;
    }

    public void changePinHash(String pinHash) {
        this.pinHash = pinHash;
    }

    /** Saldo persistido: el servicio de cobros lo recalcula al crear/editar/anular. */
    public void recalculateBalance(BigDecimal currentBalance) {
        this.currentBalance = currentBalance;
    }

    public Long getId() {
        return id;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getZone() {
        return zone;
    }

    public String getPhone() {
        return phone;
    }

    public String getCarnet() {
        return carnet;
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

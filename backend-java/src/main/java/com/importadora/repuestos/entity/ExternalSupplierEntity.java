package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "external_suppliers")
public class ExternalSupplierEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String country;

    @Column(nullable = false)
    private boolean active;

    protected ExternalSupplierEntity() {
    }

    public static ExternalSupplierEntity create(String name, String country, boolean active) {
        ExternalSupplierEntity supplier = new ExternalSupplierEntity();
        supplier.name = name;
        supplier.country = country;
        supplier.active = active;
        return supplier;
    }

    public void update(String name, String country, boolean active) {
        this.name = name;
        this.country = country;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getCountry() {
        return country;
    }

    public boolean isActive() {
        return active;
    }
}

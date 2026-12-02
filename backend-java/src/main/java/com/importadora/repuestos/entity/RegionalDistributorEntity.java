package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Distribuidor regional: tercero independiente con login propio. Solo ve los
 * pedidos y cobros que el ADMIN le asigna (AGENTS.md §4 y §7).
 */
@Entity
@Table(name = "regional_distributors")
public class RegionalDistributorEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String zone;

    @Column(nullable = false)
    private boolean active;

    protected RegionalDistributorEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getZone() {
        return zone;
    }

    public boolean isActive() {
        return active;
    }
}

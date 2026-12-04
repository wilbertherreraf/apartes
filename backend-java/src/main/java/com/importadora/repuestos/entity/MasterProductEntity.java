package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "master_products")
public class MasterProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "internal_code", nullable = false)
    private String internalCode;

    @Column(nullable = false)
    private String description;

    private String brand;

    @Column(name = "compatible_vehicle")
    private String compatibleVehicle;

    @Column(name = "reference_oem")
    private String referenceOem;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected MasterProductEntity() {
    }

    public MasterProductEntity(
            String internalCode,
            String description,
            String brand,
            String compatibleVehicle,
            String referenceOem) {
        this.internalCode = internalCode;
        this.description = description;
        this.brand = brand;
        this.compatibleVehicle = compatibleVehicle;
        this.referenceOem = referenceOem;
        this.active = true;
        this.createdAt = Instant.now();
    }

    /** Ultimo documento publicado gana la descripcion (prevalencia §4). */
    public void refreshFrom(
            String description,
            String brand,
            String compatibleVehicle,
            String referenceOem) {
        this.description = description;
        this.brand = brand;
        this.compatibleVehicle = compatibleVehicle;
        this.referenceOem = referenceOem;
    }

    /** Edicion manual del ABM: `internal_code` es inmutable y no se toca aqui. */
    public void update(
            String description,
            String brand,
            String compatibleVehicle,
            String referenceOem,
            boolean active) {
        this.description = description;
        this.brand = brand;
        this.compatibleVehicle = compatibleVehicle;
        this.referenceOem = referenceOem;
        this.active = active;
    }

    public Long getId() {
        return id;
    }

    public String getInternalCode() {
        return internalCode;
    }

    public String getDescription() {
        return description;
    }

    public String getBrand() {
        return brand;
    }

    public String getCompatibleVehicle() {
        return compatibleVehicle;
    }

    public String getReferenceOem() {
        return referenceOem;
    }

    public boolean isActive() {
        return active;
    }
}

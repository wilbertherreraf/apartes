package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "staging_products")
public class StagingProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "document_id", nullable = false)
    private Long documentId;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    /** Fila cruda tal como se leyo del Excel. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private Map<String, Object> raw;

    @Column(name = "supplier_code")
    private String supplierCode;

    private String description;

    private String brand;

    @Column(name = "compatible_vehicle")
    private String compatibleVehicle;

    @Column(name = "reference_oem")
    private String referenceOem;

    @Column(name = "cost_original")
    private BigDecimal costOriginal;

    @Column(name = "pieces_per_bundle")
    private Integer piecesPerBundle;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "error_codes", nullable = false)
    private List<String> errorCodes = new ArrayList<>();

    protected StagingProductEntity() {
    }

    public StagingProductEntity(
            Long documentId,
            int rowNumber,
            Map<String, Object> raw,
            String supplierCode,
            String description,
            String brand,
            String compatibleVehicle,
            String referenceOem,
            BigDecimal costOriginal,
            Integer piecesPerBundle,
            List<String> errorCodes) {
        this.documentId = documentId;
        this.rowNumber = rowNumber;
        this.raw = raw;
        this.supplierCode = supplierCode;
        this.description = description;
        this.brand = brand;
        this.compatibleVehicle = compatibleVehicle;
        this.referenceOem = referenceOem;
        this.costOriginal = costOriginal;
        this.piecesPerBundle = piecesPerBundle;
        this.errorCodes = new ArrayList<>(errorCodes);
    }

    public Long getId() {
        return id;
    }

    public int getRowNumber() {
        return rowNumber;
    }

    public String getSupplierCode() {
        return supplierCode;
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

    public BigDecimal getCostOriginal() {
        return costOriginal;
    }

    public Integer getPiecesPerBundle() {
        return piecesPerBundle;
    }

    public List<String> getErrorCodes() {
        return List.copyOf(errorCodes);
    }
}

package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "import_documents")
public class ImportDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;

    @Column(name = "profile_id", nullable = false)
    private Long profileId;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "porcentaje_adicion", nullable = false)
    private BigDecimal porcentajeAdicion;

    @Column(name = "tasa_cambio_usd_bs", nullable = false)
    private BigDecimal tasaCambioUsdBs;

    @Column(name = "flete_total", nullable = false)
    private BigDecimal fleteTotal;

    @Column(name = "aduana_total", nullable = false)
    private BigDecimal aduanaTotal;

    @Column(name = "poliza_total", nullable = false)
    private BigDecimal polizaTotal;

    @Column(nullable = false)
    private String status;

    @Column(name = "uploaded_by")
    private Long uploadedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected ImportDocumentEntity() {
    }

    public static ImportDocumentEntity staging(
            Long supplierId,
            Long profileId,
            String fileName,
            BigDecimal porcentajeAdicion,
            BigDecimal tasaCambioUsdBs,
            BigDecimal fleteTotal,
            BigDecimal aduanaTotal,
            BigDecimal polizaTotal,
            Long uploadedBy) {
        ImportDocumentEntity document = new ImportDocumentEntity();
        document.supplierId = supplierId;
        document.profileId = profileId;
        document.fileName = fileName;
        document.porcentajeAdicion = porcentajeAdicion;
        document.tasaCambioUsdBs = tasaCambioUsdBs;
        document.fleteTotal = fleteTotal;
        document.aduanaTotal = aduanaTotal;
        document.polizaTotal = polizaTotal;
        document.status = "STAGING";
        document.uploadedBy = uploadedBy;
        document.createdAt = Instant.now();
        return document;
    }

    public void markPublished() {
        this.status = "PUBLISHED";
        this.publishedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public Long getProfileId() {
        return profileId;
    }

    public String getFileName() {
        return fileName;
    }

    public BigDecimal getPorcentajeAdicion() {
        return porcentajeAdicion;
    }

    public BigDecimal getTasaCambioUsdBs() {
        return tasaCambioUsdBs;
    }

    public BigDecimal getFleteTotal() {
        return fleteTotal;
    }

    public BigDecimal getAduanaTotal() {
        return aduanaTotal;
    }

    public BigDecimal getPolizaTotal() {
        return polizaTotal;
    }

    public String getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

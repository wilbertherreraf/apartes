package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "import_profiles")
public class ImportProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    /** EXCEL | PDF_DIGITAL */
    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private boolean active;

    /** Fila Excel (1-based) donde esta la cabecera. PDM la tiene en la 14. */
    @Column(name = "header_row", nullable = false)
    private int headerRow = 1;

    /** Moneda en la que el proveedor cotiza el costo: USD | BOB. */
    @Column(name = "price_currency", nullable = false)
    private String priceCurrency = "USD";

    /**
     * Mapa campo logico -> letra de columna Excel, p. ej.
     * {"supplierCode":"A","description":"B","cost":"F"}.
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "column_map", nullable = false)
    private Map<String, String> columnMap;

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getType() {
        return type;
    }

    public boolean isActive() {
        return active;
    }

    public int getHeaderRow() {
        return headerRow;
    }

    public String getPriceCurrency() {
        return priceCurrency;
    }

    public Map<String, String> getColumnMap() {
        return columnMap;
    }
}

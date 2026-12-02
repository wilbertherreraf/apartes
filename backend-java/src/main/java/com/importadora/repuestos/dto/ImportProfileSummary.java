package com.importadora.repuestos.dto;

/** Perfil de importación visible para el panel (no expone column_map). */
public record ImportProfileSummary(
        Long id,
        String name,
        String type,
        int headerRow,
        String priceCurrency) {
}

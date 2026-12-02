package com.importadora.repuestos.dto;

public record PublishSummary(
        Long documentId,
        int published,
        int skipped,
        int productsCreated,
        int productsUpdated,
        int pricesChanged) {
}

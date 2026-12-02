package com.importadora.repuestos.dto;

import java.time.Instant;

public record ImportDocumentSummary(
        Long id,
        String fileName,
        String status,
        Instant createdAt,
        Instant publishedAt) {
}

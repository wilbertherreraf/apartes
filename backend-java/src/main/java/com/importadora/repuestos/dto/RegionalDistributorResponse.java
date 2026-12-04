package com.importadora.repuestos.dto;

public record RegionalDistributorResponse(
        Long id,
        String name,
        String zone,
        boolean active) {
}

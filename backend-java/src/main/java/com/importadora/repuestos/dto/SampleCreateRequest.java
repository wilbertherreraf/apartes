package com.importadora.repuestos.dto;

public record SampleCreateRequest(
        Long customerId,
        Long productId,
        Integer quantity) {
}

package com.importadora.repuestos.dto;

public record OrderLineRequest(
        Long productId,
        Integer quantity) {
}

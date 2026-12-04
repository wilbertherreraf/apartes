package com.importadora.repuestos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ExternalSupplierRequest(
        @NotBlank @Size(min = 2, max = 150, message = "name debe tener entre 2 y 150 caracteres")
        String name,
        String country,
        Boolean active) {
}

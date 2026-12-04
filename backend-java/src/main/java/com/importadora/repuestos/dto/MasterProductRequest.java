package com.importadora.repuestos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Alta/edicion de producto maestro desde el ABM. */
public record MasterProductRequest(
        @NotBlank @Size(max = 100, message = "internalCode admite hasta 100 caracteres")
        String internalCode,
        @NotBlank @Size(max = 500, message = "description admite hasta 500 caracteres")
        String description,
        String brand,
        String compatibleVehicle,
        String referenceOem,
        Boolean active) {
}

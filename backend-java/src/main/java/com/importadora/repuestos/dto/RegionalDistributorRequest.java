package com.importadora.repuestos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegionalDistributorRequest(
        @NotBlank @Size(min = 2, max = 150, message = "name debe tener entre 2 y 150 caracteres")
        String name,
        @NotBlank @Size(min = 2, max = 100, message = "zone debe tener entre 2 y 100 caracteres")
        String zone,
        Boolean active) {
}

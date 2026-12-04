package com.importadora.repuestos.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Alta/edicion de usuario. `password` es obligatorio en POST (lo valida el
 * servicio) y opcional en PUT; si viene, minimo 8 caracteres.
 */
public record UserRequest(
        @NotBlank @Email(message = "email invalido")
        String email,
        @NotBlank(message = "role es obligatorio")
        String role,
        Boolean active,
        @Size(min = 8, message = "password debe tener al menos 8 caracteres")
        String password,
        Long customerId,
        Long distributorId) {
}

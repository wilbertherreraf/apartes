package com.importadora.repuestos.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Alta/edicion de cliente desde el panel. `pin` solo se exige en el alta; en la
 * edicion es opcional (si viene, se re-hashea).
 */
public record CustomerRequest(
        @NotBlank @Size(min = 2, max = 100, message = "ownerName debe tener entre 2 y 100 caracteres")
        String ownerName,
        String zone,
        @Pattern(regexp = "^(\\+591)?[0-9]{7,8}$", message = "phone debe ser 7-8 digitos con +591 opcional")
        String phone,
        @Pattern(regexp = "^[0-9]{6,8}(-[A-Z]{1,2})?$", message = "carnet debe ser 6-8 digitos con extension opcional")
        String carnet,
        @DecimalMin(value = "0", message = "informativeCreditLimit debe ser >= 0")
        BigDecimal informativeCreditLimit,
        @Pattern(regexp = "^[0-9]{4,6}$", message = "pin debe tener 4-6 digitos")
        String pin,
        Boolean active) {
}

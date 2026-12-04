package com.importadora.repuestos.exception;

/** Entrada invalida que no cubre Bean Validation (p. ej. paginacion). Responde 400. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}

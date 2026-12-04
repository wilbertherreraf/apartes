package com.importadora.repuestos.exception;

/** Duplicidad de una clave unica (email, internal_code, carnet). Responde 409. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}

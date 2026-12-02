package com.importadora.repuestos.exception;

/** Regla de negocio violada: se responde 422, nunca 500. */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}

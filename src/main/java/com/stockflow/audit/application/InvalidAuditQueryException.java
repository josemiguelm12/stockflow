package com.stockflow.audit.application;

/** Filtro o paginación inválidos; el mensaje nunca incluye el valor recibido. */
public class InvalidAuditQueryException extends RuntimeException {

    private final String field;

    public InvalidAuditQueryException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}

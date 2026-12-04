package com.stockflow.permission.application;

/** Parámetro de consulta inválido; el mensaje no repite el valor recibido. */
public class InvalidPermissionQueryException extends RuntimeException {

    private final String field;

    public InvalidPermissionQueryException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}

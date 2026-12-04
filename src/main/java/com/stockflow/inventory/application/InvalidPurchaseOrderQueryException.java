package com.stockflow.inventory.application;

/** Parámetro de consulta inválido; el mensaje no repite el valor recibido. */
public class InvalidPurchaseOrderQueryException extends RuntimeException {

    private final String field;

    public InvalidPurchaseOrderQueryException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}

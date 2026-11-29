package com.stockflow.audit.domain;

/** Tipos de entidad que pueden aparecer en el historial. El valor persistido es el nombre del enum. */
public enum AuditEntityType {
    PERMISSION_REQUEST,
    DOCUMENT,
    USER
}

package com.stockflow.audit.application;

/** El actor no es un ADMIN activo (o no hay actor): el historial no se consulta. */
public class AuditAccessDeniedException extends RuntimeException {
}

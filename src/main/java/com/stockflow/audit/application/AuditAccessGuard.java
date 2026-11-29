package com.stockflow.audit.application;

import java.util.UUID;

/** Puerto de autorización: consulta en la base (no en el token) si el actor es un ADMIN activo. */
public interface AuditAccessGuard {

    boolean isActiveAdmin(UUID userId);
}

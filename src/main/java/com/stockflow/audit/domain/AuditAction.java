package com.stockflow.audit.domain;

import java.util.Set;

import static com.stockflow.audit.domain.AuditEntityType.DOCUMENT;
import static com.stockflow.audit.domain.AuditEntityType.PERMISSION_REQUEST;
import static com.stockflow.audit.domain.AuditEntityType.USER;

/**
 * Las nueve acciones auditadas (RF-AUD-02 a RF-AUD-05). Cada acción fija su tipo de entidad y la lista cerrada de
 * campos que pueden figurar en los valores anterior y nuevo: nada que no esté aquí llega al historial, de modo que
 * una contraseña, un hash o un token no puede registrarse ni por error.
 */
public enum AuditAction {

    PERMISSION_REQUEST_APPROVED(PERMISSION_REQUEST, Set.of("status")),
    PERMISSION_REQUEST_REJECTED(PERMISSION_REQUEST, Set.of("status")),
    DOCUMENT_UPLOADED(DOCUMENT, Set.of("exists", "deleted", "mediaType", "sizeBytes")),
    DOCUMENT_DELETED(DOCUMENT, Set.of("exists", "deleted")),
    USER_ROLE_CHANGED(USER, Set.of("role")),
    USER_DEACTIVATED(USER, Set.of("accountStatus")),
    USER_REACTIVATED(USER, Set.of("accountStatus")),
    /** Restablecimiento completado por el propio usuario con el token de recuperación. */
    PASSWORD_RESET_COMPLETED_BY_SELF(USER, Set.of("recoveryPending", "passwordChanged")),
    /** Restablecimiento iniciado o forzado por un ADMIN sobre otro usuario (o sobre sí mismo). */
    PASSWORD_RESET_FORCED_BY_ADMIN(USER, Set.of("passwordResetRequired"));

    private final AuditEntityType entityType;
    private final Set<String> allowedFields;

    AuditAction(AuditEntityType entityType, Set<String> allowedFields) {
        this.entityType = entityType;
        this.allowedFields = allowedFields;
    }

    public AuditEntityType entityType() {
        return entityType;
    }

    public Set<String> allowedFields() {
        return allowedFields;
    }
}

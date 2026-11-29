package com.stockflow.audit.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Registro inmutable del historial (RF-AUD-01): id, quién actuó, qué acción, tipo e id de la entidad, instante UTC y
 * los valores anterior y nuevo. Los valores son mapas planos con campos de la lista cerrada de la acción; los
 * valores solo pueden ser texto corto, booleanos o enteros.
 */
public record AuditEntry(UUID id, UUID actorUserId, AuditAction action, AuditEntityType entityType, UUID entityId,
                         Instant occurredAt, Map<String, Object> previousValue, Map<String, Object> newValue) {

    private static final int MAX_TEXT_LENGTH = 100;

    public AuditEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(actorUserId, "actorUserId");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(entityType, "entityType");
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (entityType != action.entityType()) {
            throw new IllegalArgumentException("entityType does not match action " + action);
        }
        previousValue = sanitized(action, previousValue, "previousValue");
        newValue = sanitized(action, newValue, "newValue");
    }

    private static Map<String, Object> sanitized(AuditAction action, Map<String, Object> values, String name) {
        Objects.requireNonNull(values, name);
        Map<String, Object> copy = new LinkedHashMap<>();
        values.forEach((key, value) -> {
            if (!action.allowedFields().contains(key)) {
                throw new IllegalArgumentException(name + " field not allowed for " + action + ": " + key);
            }
            boolean simple = value instanceof Boolean || value instanceof Integer || value instanceof Long
                    || (value instanceof String text && text.length() <= MAX_TEXT_LENGTH);
            if (!simple) {
                throw new IllegalArgumentException(name + " field " + key + " must be a short text, boolean or integer");
            }
            copy.put(key, value);
        });
        return Collections.unmodifiableMap(copy);
    }
}

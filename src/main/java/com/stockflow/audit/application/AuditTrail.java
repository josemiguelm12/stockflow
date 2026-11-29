package com.stockflow.audit.application;

import com.stockflow.audit.domain.AuditAction;

import java.util.Map;
import java.util.UUID;

/**
 * Puerto que usan los casos de uso de negocio para dejar constancia. Debe invocarse dentro de la transacción de la
 * operación y solo cuando esta ha tenido éxito: si el registro falla, falla (y se revierte) la operación.
 */
public interface AuditTrail {

    void record(UUID actorId, AuditAction action, UUID entityId, Map<String, Object> previous,
                Map<String, Object> next);
}

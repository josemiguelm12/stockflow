package com.stockflow.audit.application;

import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Repositorio del historial: SOLO inserción y consulta (RF-AUD-06). No existe operación de actualización ni de
 * borrado, y no debe añadirse ninguna.
 */
public interface AuditLogRepository {

    void insert(AuditEntry entry);

    /** Filtros combinables; {@code null} = sin filtrar. Orden estable: occurred_at DESC, id DESC. */
    List<AuditEntry> find(Filter filter, int size, long offset);

    long count(Filter filter);

    /** {@code from} inclusivo, {@code to} exclusivo. */
    record Filter(UUID actorUserId, AuditEntityType entityType, Instant from, Instant to) {
    }
}

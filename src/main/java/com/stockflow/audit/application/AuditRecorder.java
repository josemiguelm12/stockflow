package com.stockflow.audit.application;

import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

/** Construye el registro (id y fecha UTC los fija el servidor) y lo inserta en la transacción en curso. */
@Service
public class AuditRecorder implements AuditTrail {

    private final AuditLogRepository logs;
    private final Clock clock;

    public AuditRecorder(AuditLogRepository logs, Clock clock) {
        this.logs = logs;
        this.clock = clock;
    }

    /** MANDATORY: sin transacción de negocio abierta no se escribe nada (jamás una auditoría "huérfana"). */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID actorId, AuditAction action, UUID entityId, Map<String, Object> previous,
                       Map<String, Object> next) {
        logs.insert(new AuditEntry(UUID.randomUUID(), actorId, action, action.entityType(), entityId,
                clock.instant(), previous, next));
    }
}

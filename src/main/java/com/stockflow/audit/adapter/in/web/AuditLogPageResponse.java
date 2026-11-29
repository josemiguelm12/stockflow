package com.stockflow.audit.adapter.in.web;

import com.stockflow.audit.application.ListAuditLogs;
import com.stockflow.audit.domain.AuditEntry;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Página del historial. Los valores anterior/nuevo ya son mapas con campos de lista cerrada. */
record AuditLogPageResponse(List<Item> items, int page, int size, long totalElements, long totalPages) {

    record Item(UUID id, UUID userId, String action, String entityType, UUID entityId, Instant occurredAt,
                Map<String, Object> previousValue, Map<String, Object> newValue) {

        static Item from(AuditEntry entry) {
            return new Item(entry.id(), entry.actorUserId(), entry.action().name(), entry.entityType().name(),
                    entry.entityId(), entry.occurredAt(), entry.previousValue(), entry.newValue());
        }
    }

    static AuditLogPageResponse from(ListAuditLogs.Page page) {
        return new AuditLogPageResponse(page.items().stream().map(Item::from).toList(), page.page(), page.size(),
                page.totalElements(), page.totalPages());
    }
}

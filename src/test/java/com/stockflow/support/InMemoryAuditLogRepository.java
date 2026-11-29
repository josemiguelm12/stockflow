package com.stockflow.support;

import com.stockflow.audit.application.AuditLogRepository;
import com.stockflow.audit.domain.AuditEntry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Repositorio de auditoría en memoria para pruebas unitarias (sin Spring ni base de datos). */
public class InMemoryAuditLogRepository implements AuditLogRepository {

    private final List<AuditEntry> entries = new ArrayList<>();

    @Override
    public void insert(AuditEntry entry) {
        entries.add(entry);
    }

    @Override
    public List<AuditEntry> find(Filter filter, int size, long offset) {
        return entries.stream()
                .filter(e -> matches(filter, e))
                .sorted(Comparator.comparing(AuditEntry::occurredAt).thenComparing(AuditEntry::id).reversed())
                .skip(offset)
                .limit(size)
                .toList();
    }

    @Override
    public long count(Filter filter) {
        return entries.stream().filter(e -> matches(filter, e)).count();
    }

    public List<AuditEntry> entries() {
        return List.copyOf(entries);
    }

    public AuditEntry only() {
        if (entries.size() != 1) {
            throw new AssertionError("expected exactly one audit entry but found " + entries.size());
        }
        return entries.get(0);
    }

    private static boolean matches(Filter f, AuditEntry e) {
        return (f.actorUserId() == null || f.actorUserId().equals(e.actorUserId()))
                && (f.entityType() == null || f.entityType() == e.entityType())
                && (f.from() == null || !e.occurredAt().isBefore(f.from()))
                && (f.to() == null || e.occurredAt().isBefore(f.to()));
    }
}

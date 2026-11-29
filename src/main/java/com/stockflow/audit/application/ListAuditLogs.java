package com.stockflow.audit.application;

import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;

/**
 * RF-AUD-07: consulta administrativa del historial. La autorización se revalida aquí (además de SecurityConfig) para
 * cubrir invocaciones directas. Convenciones temporales de los reportes: UTC, {@code desde} inclusivo y
 * {@code hasta} exclusivo; acepta {@code yyyy-MM-dd} (medianoche UTC) o un instante ISO-8601 con zona.
 */
@Service
public class ListAuditLogs {

    static final int MAX_PAGE_SIZE = 100;

    public record Page(List<AuditEntry> items, int page, int size, long totalElements, long totalPages) {
    }

    private final AuditLogRepository logs;
    private final AuditAccessGuard guard;

    public ListAuditLogs(AuditLogRepository logs, AuditAccessGuard guard) {
        this.logs = logs;
        this.guard = guard;
    }

    /** Parámetros en texto tal como llegan; todos opcionales salvo el actor. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(UUID actorId, String userId, String entityType, String desde, String hasta, int page, int size) {
        if (actorId == null || !guard.isActiveAdmin(actorId)) {
            throw new AuditAccessDeniedException();
        }
        if (page < 0) {
            throw new InvalidAuditQueryException("page", "must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidAuditQueryException("size", "must be between 1 and " + MAX_PAGE_SIZE);
        }
        AuditLogRepository.Filter filter = new AuditLogRepository.Filter(parseUser(userId), parseType(entityType),
                parseInstant("desde", desde), parseInstant("hasta", hasta));
        if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
            throw new InvalidAuditQueryException("desde", "must not be after hasta");
        }
        long total = logs.count(filter);
        List<AuditEntry> items = logs.find(filter, size, (long) page * size);
        long totalPages = total == 0 ? 0 : (total + size - 1) / size;
        return new Page(items, page, size, total, totalPages);
    }

    private static UUID parseUser(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException e) {
            throw new InvalidAuditQueryException("userId", "must be a valid UUID");
        }
    }

    private static AuditEntityType parseType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return AuditEntityType.valueOf(value.trim());
        } catch (IllegalArgumentException e) {
            throw new InvalidAuditQueryException("entityType", "must be one of PERMISSION_REQUEST, DOCUMENT, USER");
        }
    }

    private static Instant parseInstant(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            if (text.length() == 10) {
                return LocalDate.parse(text).atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException e) {
            throw new InvalidAuditQueryException(field, "must be an ISO-8601 UTC date or instant");
        }
    }
}

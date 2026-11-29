package com.stockflow.audit.adapter.out.persistence;

import com.stockflow.audit.application.AuditLogRepository;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.stockflow.shared.persistence.Timestamps.utc;

/** Solo INSERT y SELECT. Los fragmentos de SQL son constantes; todo valor del usuario viaja como parámetro. */
@Repository
class JdbcAuditLogRepository implements AuditLogRepository {

    private static final TypeReference<Map<String, Object>> VALUES = new TypeReference<>() { };

    private final JdbcClient jdbc;
    private final JsonMapper json = JsonMapper.builder().build();

    JdbcAuditLogRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(AuditEntry entry) {
        jdbc.sql("""
                INSERT INTO audit_logs (id, actor_user_id, action, entity_type, entity_id, occurred_at,
                                        previous_value, new_value)
                VALUES (:id, :actor, :action, :entityType, :entityId, :occurredAt,
                        CAST(:previous AS jsonb), CAST(:next AS jsonb))
                """)
                .param("id", entry.id())
                .param("actor", entry.actorUserId())
                .param("action", entry.action().name())
                .param("entityType", entry.entityType().name())
                .param("entityId", entry.entityId())
                .param("occurredAt", utc(entry.occurredAt()))
                .param("previous", json.writeValueAsString(entry.previousValue()))
                .param("next", json.writeValueAsString(entry.newValue()))
                .update();
    }

    @Override
    public List<AuditEntry> find(Filter filter, int size, long offset) {
        var statement = jdbc.sql("""
                SELECT id, actor_user_id, action, entity_type, entity_id, occurred_at, previous_value, new_value
                FROM audit_logs
                """ + where(filter) + """
                ORDER BY occurred_at DESC, id DESC
                LIMIT :size OFFSET :offset
                """)
                .param("size", size)
                .param("offset", offset);
        return bind(statement, filter).query(mapper()).list();
    }

    @Override
    public long count(Filter filter) {
        return bind(jdbc.sql("SELECT count(*) FROM audit_logs " + where(filter)), filter)
                .query(Long.class).single();
    }

    /** Solo fragmentos fijos: cuáles se incluyen depende de qué filtros llegan, nunca de su contenido. */
    private static String where(Filter filter) {
        StringBuilder sql = new StringBuilder("WHERE 1 = 1 ");
        if (filter.actorUserId() != null) {
            sql.append("AND actor_user_id = :actor ");
        }
        if (filter.entityType() != null) {
            sql.append("AND entity_type = :entityType ");
        }
        if (filter.from() != null) {
            sql.append("AND occurred_at >= :from ");
        }
        if (filter.to() != null) {
            sql.append("AND occurred_at < :to ");
        }
        return sql.toString();
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, Filter filter) {
        if (filter.actorUserId() != null) {
            statement = statement.param("actor", filter.actorUserId());
        }
        if (filter.entityType() != null) {
            statement = statement.param("entityType", filter.entityType().name());
        }
        if (filter.from() != null) {
            statement = statement.param("from", utc(filter.from()));
        }
        if (filter.to() != null) {
            statement = statement.param("to", utc(filter.to()));
        }
        return statement;
    }

    private RowMapper<AuditEntry> mapper() {
        return (rs, row) -> new AuditEntry(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_user_id", UUID.class),
                AuditAction.valueOf(rs.getString("action")),
                AuditEntityType.valueOf(rs.getString("entity_type")),
                rs.getObject("entity_id", UUID.class),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
                json.readValue(rs.getString("previous_value"), VALUES),
                json.readValue(rs.getString("new_value"), VALUES));
    }
}

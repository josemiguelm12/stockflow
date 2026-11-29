package com.stockflow.audit.adapter.out.persistence;

import com.stockflow.audit.application.AuditAccessGuard;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Lee rol y estado de la cuenta directamente de la base (el rol nunca sale del token). Esta consulta vive en el
 * adaptador de auditoría para que el núcleo de auditoría no dependa del módulo de identidad.
 */
@Component
class JdbcAuditAccessGuard implements AuditAccessGuard {

    private final JdbcClient jdbc;

    JdbcAuditAccessGuard(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isActiveAdmin(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM users WHERE id = :id AND role = 'ADMIN' AND account_status = 'ACTIVE'")
                .param("id", userId)
                .query(Long.class)
                .single() > 0;
    }
}

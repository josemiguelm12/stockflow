package com.stockflow.audit.adapter.in.web;

import com.stockflow.audit.application.ListAuditLogs;
import com.stockflow.identity.application.AuthenticatedUser;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consulta administrativa del historial (RF-AUD-07). Solo lectura: no hay ningún endpoint de modificación. SecurityConfig
 * exige rol ADMIN y el caso de uso lo revalida. El actor sale de la sesión, nunca de un parámetro.
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/admin/audit-logs")
class AuditLogController {

    private final ListAuditLogs listAuditLogs;

    AuditLogController(ListAuditLogs listAuditLogs) {
        this.listAuditLogs = listAuditLogs;
    }

    @GetMapping
    AuditLogPageResponse list(Authentication authentication,
                              @RequestParam(required = false) String userId,
                              @RequestParam(required = false) String entityType,
                              @RequestParam(required = false) String desde,
                              @RequestParam(required = false) String hasta,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(defaultValue = "20") int size) {
        AuthenticatedUser actor = (AuthenticatedUser) authentication.getPrincipal();
        return AuditLogPageResponse.from(listAuditLogs.list(actor.userId(), userId, entityType, desde, hasta, page, size));
    }
}

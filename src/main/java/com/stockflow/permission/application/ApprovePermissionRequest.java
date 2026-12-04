package com.stockflow.permission.application;

import com.stockflow.audit.application.AuditTrail;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.permission.domain.PermissionRequest;
import com.stockflow.permission.domain.PermissionRequestStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * RF-GP-03 y RF-GP-05: un ADMIN activo aprueba una solicitud ajena y la concesión se aplica en la misma transacción.
 * La solicitud termina en {@code APPLIED} con exactamente una concesión, o nada cambia.
 */
@Service
public class ApprovePermissionRequest {

    private static final String ADMIN = "ADMIN";
    private static final String ACTIVE = "ACTIVE";

    private final UserAdministrationRepository users;
    private final PermissionRequestRepository requests;
    private final UserPermissionRepository grants;
    private final Clock clock;
    private final PermissionEventNotifier notifier;
    private final AuditTrail audit;

    ApprovePermissionRequest(UserAdministrationRepository users, PermissionRequestRepository requests,
                             UserPermissionRepository grants, Clock clock, PermissionEventNotifier notifier,
                             AuditTrail audit) {
        this.audit = audit;
        this.users = users;
        this.requests = requests;
        this.grants = grants;
        this.clock = clock;
        this.notifier = notifier;
    }

    /**
     * El bloqueo de fila serializa decisiones concurrentes: quien espera relee la solicitud ya resuelta y la política
     * rechaza la segunda aprobación sin conceder otra fila. Si la concesión o el guardado fallan, todo se revierte.
     */
    @Transactional
    public void approve(UUID actorId, UUID requestId) {
        boolean admin = users.find(actorId)
                .filter(actor -> ADMIN.equals(actor.role()) && ACTIVE.equals(actor.accountStatus()))
                .isPresent();
        if (!admin) {
            throw new PermissionActorNotAuthorizedException();
        }
        PermissionRequest request = requests.lockById(requestId).orElseThrow(PermissionRequestNotFoundException::new);
        if (request.requestedBy().equals(actorId)) {
            throw new PermissionSelfResolutionException();
        }
        // Antes de decidir: una pendiente de un permiso ya concedido es un conflicto controlado y sigue PENDING. El
        // bloqueo por usuario cubre dos solicitudes distintas del mismo solicitante aprobadas a la vez.
        if (request.status() == PermissionRequestStatus.PENDING) {
            grants.lockGrantsOf(request.requestedBy());
            if (grants.existsByUserIdAndPermissionCode(request.requestedBy(), request.permissionCode())) {
                throw new PermissionAlreadyGrantedException();
            }
        }
        Instant now = clock.instant();
        String previousStatus = request.status().name();
        request.approve(actorId, now);
        grants.save(new GrantedPermission(UUID.randomUUID(), request.requestedBy(), request.permissionCode(),
                request.id(), now));
        request.apply(actorId, now);
        requests.save(request);
        // Estado persistido al terminar: la aprobación se aplica en esta misma transacción (PENDING -> APPLIED).
        audit.record(actorId, AuditAction.PERMISSION_REQUEST_APPROVED, request.id(),
                Map.of("status", previousStatus), Map.of("status", request.status().name()));
        notifier.requestApproved(request);
    }
}

package com.stockflow.permission.application;

import com.stockflow.audit.application.AuditRecorder;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.permission.domain.InvalidPermissionRequestException;
import com.stockflow.permission.domain.PermissionCode;
import com.stockflow.permission.domain.PermissionRequest;
import com.stockflow.support.InMemoryAuditLogRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Eventos 1 y 2 (RF-AUD-02): aprobación y rechazo de solicitudes de permiso. */
class AuditedPermissionDecisionsTest {

    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000a4401");
    private static final UUID REQUESTER = UUID.fromString("00000000-0000-0000-0000-0000000a4402");
    private static final UUID REQUEST_ID = UUID.fromString("00000000-0000-0000-0000-0000000a4403");
    private static final Instant REQUESTED_AT = Instant.parse("2026-06-01T09:00:00Z");
    private static final Instant NOW = Instant.parse("2026-06-12T10:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryAuditLogRepository auditLog = new InMemoryAuditLogRepository();
    private final AuditRecorder audit = new AuditRecorder(auditLog, clock);
    private final UserAdministrationRepository users = mock(UserAdministrationRepository.class);
    private final PermissionRequestRepository requests = mock(PermissionRequestRepository.class);
    private final UserPermissionRepository grants = mock(UserPermissionRepository.class);
    private final PermissionEventNotifier notifier = mock(PermissionEventNotifier.class);

    private final ApprovePermissionRequest approve =
            new ApprovePermissionRequest(users, requests, grants, clock, notifier, audit);
    private final RejectPermissionRequest reject = new RejectPermissionRequest(users, requests, clock, notifier, audit);

    private void pendingRequest() {
        when(users.find(ADMIN)).thenReturn(Optional.of(new ManagedUser(ADMIN, "a@example.test", "ADMIN", "ACTIVE", true)));
        when(requests.lockById(REQUEST_ID)).thenReturn(Optional.of(
                PermissionRequest.create(REQUEST_ID, REQUESTER, PermissionCode.PURCHASE_ORDER_CREATE, REQUESTED_AT)));
    }

    // ---- 1. aprobación ----

    @Test
    void approvingARequestRecordsTheAdminTheRequestAndThePendingToAppliedTransition() {
        // Arrange
        pendingRequest();

        // Act
        approve.approve(ADMIN, REQUEST_ID);

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.id()).isNotNull();
        assertThat(entry.actorUserId()).isEqualTo(ADMIN);
        assertThat(entry.action()).isEqualTo(AuditAction.PERMISSION_REQUEST_APPROVED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.PERMISSION_REQUEST);
        assertThat(entry.entityId()).isEqualTo(REQUEST_ID);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("status", "PENDING"));
        assertThat(entry.newValue()).isEqualTo(Map.of("status", "APPLIED"));
    }

    @Test
    void aSelfApprovalIsRefusedAndLeavesNoAuditEntry() {
        // Arrange: el solicitante es el propio ADMIN
        when(users.find(ADMIN)).thenReturn(Optional.of(new ManagedUser(ADMIN, "a@example.test", "ADMIN", "ACTIVE", true)));
        when(requests.lockById(REQUEST_ID)).thenReturn(Optional.of(
                PermissionRequest.create(REQUEST_ID, ADMIN, PermissionCode.PURCHASE_ORDER_CREATE, REQUESTED_AT)));

        // Act / Assert
        assertThatThrownBy(() -> approve.approve(ADMIN, REQUEST_ID)).isInstanceOf(PermissionSelfResolutionException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void approvingARequestAlreadyResolvedLeavesNoSecondAuditEntry() {
        // Arrange
        pendingRequest();
        approve.approve(ADMIN, REQUEST_ID);
        PermissionRequest resolved = PermissionRequest.create(REQUEST_ID, REQUESTER,
                PermissionCode.PURCHASE_ORDER_CREATE, REQUESTED_AT);
        resolved.approve(ADMIN, NOW);
        resolved.apply(ADMIN, NOW);
        when(requests.lockById(REQUEST_ID)).thenReturn(Optional.of(resolved));

        // Act / Assert
        assertThatThrownBy(() -> approve.approve(ADMIN, REQUEST_ID)).isInstanceOf(RuntimeException.class);
        assertThat(auditLog.entries()).hasSize(1);
    }

    // ---- 2. rechazo ----

    @Test
    void rejectingARequestRecordsTheAdminTheRequestAndThePendingToRejectedTransition() {
        // Arrange
        pendingRequest();

        // Act
        reject.reject(ADMIN, REQUEST_ID, "Not needed for the role");

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.id()).isNotNull();
        assertThat(entry.actorUserId()).isEqualTo(ADMIN);
        assertThat(entry.action()).isEqualTo(AuditAction.PERMISSION_REQUEST_REJECTED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.PERMISSION_REQUEST);
        assertThat(entry.entityId()).isEqualTo(REQUEST_ID);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("status", "PENDING"));
        assertThat(entry.newValue()).isEqualTo(Map.of("status", "REJECTED"));
    }

    @Test
    void theFreeTextRejectionReasonIsNotCopiedIntoTheAuditHistory() {
        pendingRequest();

        reject.reject(ADMIN, REQUEST_ID, "confidential justification text");

        assertThat(auditLog.only().toString()).doesNotContain("confidential justification text");
    }

    @Test
    void anInvalidRejectionReasonLeavesNoAuditEntry() {
        // Arrange
        pendingRequest();

        // Act / Assert
        assertThatThrownBy(() -> reject.reject(ADMIN, REQUEST_ID, "   "))
                .isInstanceOf(InvalidPermissionRequestException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void aNonAdminActorCannotDecideAndLeavesNoAuditEntry() {
        // Arrange
        UUID standard = UUID.fromString("00000000-0000-0000-0000-0000000a44ff");
        when(users.find(standard)).thenReturn(Optional.of(new ManagedUser(standard, "s@example.test", "STANDARD",
                "ACTIVE", true)));

        // Act / Assert
        assertThatThrownBy(() -> approve.approve(standard, REQUEST_ID))
                .isInstanceOf(PermissionActorNotAuthorizedException.class);
        assertThatThrownBy(() -> reject.reject(standard, REQUEST_ID, "no"))
                .isInstanceOf(PermissionActorNotAuthorizedException.class);
        assertThat(auditLog.entries()).isEmpty();
    }
}

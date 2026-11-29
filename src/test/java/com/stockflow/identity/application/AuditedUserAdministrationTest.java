package com.stockflow.identity.application;

import com.stockflow.audit.application.AuditRecorder;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Eventos 5 a 7 y 9 de RF-AUD-04/05: cambio de rol, desactivación, reactivación y restablecimiento administrativo. */
class AuditedUserAdministrationTest {

    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000a4201");
    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-0000000a4202");
    private static final Instant NOW = Instant.parse("2026-06-10T08:30:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryAuditLogRepository auditLog = new InMemoryAuditLogRepository();
    private final AuditRecorder audit = new AuditRecorder(auditLog, clock);
    private final UserAdministrationRepository admins = mock(UserAdministrationRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final PasswordResetIssuer issuer = mock(PasswordResetIssuer.class);

    private final ChangeUserRole changeRole = new ChangeUserRole(admins, clock, audit);
    private final ChangeUserStatus changeStatus = new ChangeUserStatus(admins, sessions, clock, audit);
    private final ForcePasswordReset forceReset = new ForcePasswordReset(admins, issuer, sessions, clock, audit);

    private void actors(String targetRole, String targetStatus, boolean everActivated, boolean resetRequired) {
        when(admins.find(ADMIN)).thenReturn(Optional.of(new ManagedUser(ADMIN, "admin@example.test", "ADMIN",
                "ACTIVE", true, false)));
        when(admins.lock(TARGET)).thenReturn(Optional.of(new ManagedUser(TARGET, "user@example.test", targetRole,
                targetStatus, everActivated, resetRequired)));
        when(admins.countActiveAdmins()).thenReturn(2L);
    }

    // ---- 5. cambio de rol ----

    @Test
    void changingARoleRecordsTheActorTheUserAndTheOldAndNewRole() {
        // Arrange
        actors("STANDARD", "ACTIVE", true, false);

        // Act
        changeRole.change(ADMIN, TARGET, "ADMIN");

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.id()).isNotNull();
        assertThat(entry.actorUserId()).isEqualTo(ADMIN);
        assertThat(entry.action()).isEqualTo(AuditAction.USER_ROLE_CHANGED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.USER);
        assertThat(entry.entityId()).isEqualTo(TARGET);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("role", "STANDARD"));
        assertThat(entry.newValue()).isEqualTo(Map.of("role", "ADMIN"));
    }

    @Test
    void aRejectedRoleChangeLeavesNoAuditEntry() {
        // Arrange: el ADMIN intenta cambiarse el rol a sí mismo (409)
        actors("STANDARD", "ACTIVE", true, false);
        when(admins.lock(ADMIN)).thenReturn(Optional.of(new ManagedUser(ADMIN, "admin@example.test", "ADMIN",
                "ACTIVE", true, false)));

        // Act / Assert
        assertThatThrownBy(() -> changeRole.change(ADMIN, ADMIN, "STANDARD")).isInstanceOf(AdminConflictException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void requestingTheRoleTheUserAlreadyHasIsIdempotentAndLeavesNoAuditEntry() {
        actors("STANDARD", "ACTIVE", true, false);

        changeRole.change(ADMIN, TARGET, "STANDARD");

        assertThat(auditLog.entries()).isEmpty();
    }

    // ---- 6. desactivación ----

    @Test
    void deactivatingAUserRecordsActiveToDisabled() {
        // Arrange
        actors("STANDARD", "ACTIVE", true, false);

        // Act
        changeStatus.change(ADMIN, TARGET, "DISABLED");

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.actorUserId()).isEqualTo(ADMIN);
        assertThat(entry.action()).isEqualTo(AuditAction.USER_DEACTIVATED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.USER);
        assertThat(entry.entityId()).isEqualTo(TARGET);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("accountStatus", "ACTIVE"));
        assertThat(entry.newValue()).isEqualTo(Map.of("accountStatus", "DISABLED"));
        verify(sessions).revokeAllForUser(TARGET, NOW);
    }

    @Test
    void deactivatingTheLastActiveAdminIsRefusedWithoutAuditEntry() {
        actors("ADMIN", "ACTIVE", true, false);
        when(admins.countActiveAdmins()).thenReturn(1L);

        assertThatThrownBy(() -> changeStatus.change(ADMIN, TARGET, "DISABLED"))
                .isInstanceOf(AdminConflictException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    // ---- 7. reactivación ----

    @Test
    void reactivatingAUserRecordsDisabledToActive() {
        // Arrange
        actors("STANDARD", "DISABLED", true, false);

        // Act
        changeStatus.change(ADMIN, TARGET, "ACTIVE");

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.actorUserId()).isEqualTo(ADMIN);
        assertThat(entry.action()).isEqualTo(AuditAction.USER_REACTIVATED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.USER);
        assertThat(entry.entityId()).isEqualTo(TARGET);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("accountStatus", "DISABLED"));
        assertThat(entry.newValue()).isEqualTo(Map.of("accountStatus", "ACTIVE"));
    }

    @Test
    void anInvalidReactivationOfANeverActivatedUserLeavesNoAuditEntry() {
        actors("STANDARD", "DISABLED", false, false);

        assertThatThrownBy(() -> changeStatus.change(ADMIN, TARGET, "ACTIVE"))
                .isInstanceOf(AdminConflictException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    // ---- 9. restablecimiento administrativo ----

    @Test
    void anAdminForcedResetRecordsTheAdminAsActorAndTheTargetAsEntity() {
        // Arrange
        actors("STANDARD", "ACTIVE", true, false);

        // Act
        forceReset.force(ADMIN, TARGET);

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.actorUserId()).isEqualTo(ADMIN);
        assertThat(entry.action()).isEqualTo(AuditAction.PASSWORD_RESET_FORCED_BY_ADMIN);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.USER);
        assertThat(entry.entityId()).isEqualTo(TARGET);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("passwordResetRequired", false));
        assertThat(entry.newValue()).isEqualTo(Map.of("passwordResetRequired", true));
        verify(issuer).issue(any(), any(), any());
    }

    @Test
    void anAdminForcedResetNeverStoresPasswordsHashesOrTokens() {
        // Arrange
        actors("STANDARD", "ACTIVE", true, true);

        // Act
        forceReset.force(ADMIN, TARGET);

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.toString().toLowerCase()).doesNotContain("hash", "token", "secret", "user@example.test");
        assertThat(entry.previousValue()).isEqualTo(Map.of("passwordResetRequired", true));
        assertThat(entry.newValue().keySet()).containsExactly("passwordResetRequired");
    }

    @Test
    void aForcedResetOnANonActiveTargetLeavesNoAuditEntry() {
        actors("STANDARD", "DISABLED", true, false);

        assertThatThrownBy(() -> forceReset.force(ADMIN, TARGET)).isInstanceOf(AdminConflictException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void aFailureWritingTheAuditEntryAbortsTheBusinessOperationWithTheSameException() {
        // Arrange: un repositorio de auditoría que falla; la excepción debe llegar al llamador (y revertir la transacción)
        actors("STANDARD", "ACTIVE", true, false);
        AuditRecorder failing = new AuditRecorder(new InMemoryAuditLogRepository() {
            @Override
            public void insert(AuditEntry entry) {
                throw new IllegalStateException("audit store down");
            }
        }, clock);
        ChangeUserRole role = new ChangeUserRole(admins, clock, failing);

        // Act / Assert
        assertThatThrownBy(() -> role.change(ADMIN, TARGET, "ADMIN"))
                .isInstanceOf(IllegalStateException.class).hasMessage("audit store down");
    }
}

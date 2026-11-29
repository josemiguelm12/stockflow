package com.stockflow.identity.application;

import com.stockflow.audit.application.AuditRecorder;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import com.stockflow.identity.domain.ActivationToken;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Evento 8 (RF-AUD-05): restablecimiento completado por el propio usuario con el token de recuperación. */
class AuditedPasswordResetTest {

    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-0000000a4301");
    private static final Instant NOW = Instant.parse("2026-06-11T09:00:00Z");
    private static final String RAW_TOKEN = "raw-recovery-token-value-0123456789";
    private static final String NEW_PASSWORD = "N3w-Str0ng-Passw0rd!";
    private static final String NEW_HASH = "$2a$10$hashed-new-password-value";

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryAuditLogRepository auditLog = new InMemoryAuditLogRepository();
    private final AuditRecorder audit = new AuditRecorder(auditLog, clock);
    private final PasswordResetTokenRepository tokens = mock(PasswordResetTokenRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final SessionRepository sessions = mock(SessionRepository.class);
    private final PasswordHasher hasher = mock(PasswordHasher.class);
    private final ResetPassword resetPassword = new ResetPassword(tokens, users, sessions, hasher, clock, audit);

    private void validToken() {
        String tokenHash = ActivationToken.hash(RAW_TOKEN);
        when(tokens.findOwner(tokenHash)).thenReturn(Optional.of(OWNER));
        when(users.lockActivePasswordHash(OWNER)).thenReturn(Optional.of("$2a$10$old-hash"));
        when(tokens.consume(tokenHash, NOW)).thenReturn(Optional.of(OWNER));
        when(hasher.hash(NEW_PASSWORD)).thenReturn(NEW_HASH);
    }

    @Test
    void aSelfServiceResetRecordsTheTokenOwnerAsActorAndEntity() {
        // Arrange
        validToken();

        // Act
        resetPassword.reset(RAW_TOKEN, NEW_PASSWORD);

        // Assert
        AuditEntry entry = auditLog.only();
        assertThat(entry.id()).isNotNull();
        assertThat(entry.actorUserId()).isEqualTo(OWNER);
        assertThat(entry.action()).isEqualTo(AuditAction.PASSWORD_RESET_COMPLETED_BY_SELF);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.USER);
        assertThat(entry.entityId()).isEqualTo(OWNER);
        assertThat(entry.occurredAt()).isEqualTo(NOW);
        assertThat(entry.previousValue()).isEqualTo(Map.of("recoveryPending", true, "passwordChanged", false));
        assertThat(entry.newValue()).isEqualTo(Map.of("recoveryPending", false, "passwordChanged", true));
        verify(users).updatePassword(OWNER, NEW_HASH, NOW);
    }

    @Test
    void theActorComesFromTheValidatedTokenAndNotFromAnyClientSuppliedId() {
        // Arrange: el método solo recibe token y contraseña; el dueño lo resuelve el repositorio de tokens
        UUID someoneElse = UUID.fromString("00000000-0000-0000-0000-0000000a43ff");
        validToken();

        // Act
        resetPassword.reset(RAW_TOKEN, NEW_PASSWORD);

        // Assert
        assertThat(auditLog.only().actorUserId()).isEqualTo(OWNER).isNotEqualTo(someoneElse);
        assertThat(ResetPassword.class.getDeclaredMethods())
                .filteredOn(m -> m.getName().equals("reset"))
                .allMatch(m -> m.getParameterCount() == 2 && m.getParameterTypes()[0] == String.class);
    }

    @Test
    void theAuditEntryNeverContainsThePasswordTheHashOrTheToken() {
        // Arrange
        validToken();

        // Act
        resetPassword.reset(RAW_TOKEN, NEW_PASSWORD);

        // Assert
        String everything = auditLog.only().toString() + ActivationToken.hash(RAW_TOKEN);
        String entryOnly = auditLog.only().toString();
        assertThat(entryOnly).doesNotContain(NEW_PASSWORD, NEW_HASH, RAW_TOKEN, ActivationToken.hash(RAW_TOKEN));
        assertThat(entryOnly.toLowerCase()).doesNotContain("$2a$", "bearer");
        assertThat(everything).isNotBlank();
    }

    @Test
    void anInvalidTokenLeavesNoAuditEntry() {
        // Arrange: token desconocido
        when(tokens.findOwner(any())).thenReturn(Optional.empty());

        // Act / Assert
        assertThatThrownBy(() -> resetPassword.reset("unknown-token", NEW_PASSWORD))
                .isInstanceOf(InvalidPasswordResetTokenException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void aWeakPasswordIsRejectedBeforeTouchingTheTokenAndLeavesNoAuditEntry() {
        assertThatThrownBy(() -> resetPassword.reset(RAW_TOKEN, "abc")).isInstanceOf(InvalidInputException.class);

        assertThat(auditLog.entries()).isEmpty();
        verify(tokens, never()).consume(any(), any());
    }

    @Test
    void anAlreadyConsumedTokenLeavesNoAuditEntry() {
        // Arrange: el token existe pero ya no es consumible
        String tokenHash = ActivationToken.hash(RAW_TOKEN);
        when(tokens.findOwner(tokenHash)).thenReturn(Optional.of(OWNER));
        when(users.lockActivePasswordHash(OWNER)).thenReturn(Optional.of("$2a$10$old-hash"));
        when(tokens.consume(tokenHash, NOW)).thenReturn(Optional.empty());

        // Act / Assert
        assertThatThrownBy(() -> resetPassword.reset(RAW_TOKEN, NEW_PASSWORD))
                .isInstanceOf(InvalidPasswordResetTokenException.class);
        assertThat(auditLog.entries()).isEmpty();
    }

    @Test
    void requestingARecoveryOnlyIssuesATokenAndIsNotAuditedAsAReset() {
        // Arrange: solicitar la recuperación no es completar un restablecimiento
        UserRepository requestUsers = mock(UserRepository.class);
        PasswordResetIssuer issuer = mock(PasswordResetIssuer.class);
        when(requestUsers.lockActiveIdByEmail("user@example.test")).thenReturn(Optional.of(OWNER));
        RequestPasswordReset request = new RequestPasswordReset(requestUsers, issuer, clock);

        // Act
        request.request("user@example.test");

        // Assert
        verify(issuer).issue(OWNER, "user@example.test", NOW);
        assertThat(auditLog.entries()).isEmpty();
    }
}

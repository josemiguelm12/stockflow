package com.stockflow.audit.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditEntryTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-0000000a4001");
    private static final UUID ACTOR = UUID.fromString("00000000-0000-0000-0000-0000000a4002");
    private static final UUID ENTITY = UUID.fromString("00000000-0000-0000-0000-0000000a4003");
    private static final Instant AT = Instant.parse("2026-05-01T10:15:30Z");

    @Test
    void anEntryCarriesEveryFieldOfRfAud01() {
        // Arrange / Act
        AuditEntry entry = new AuditEntry(ID, ACTOR, AuditAction.USER_ROLE_CHANGED, AuditEntityType.USER, ENTITY, AT,
                Map.of("role", "STANDARD"), Map.of("role", "ADMIN"));

        // Assert
        assertThat(entry.id()).isEqualTo(ID);
        assertThat(entry.actorUserId()).isEqualTo(ACTOR);
        assertThat(entry.action()).isEqualTo(AuditAction.USER_ROLE_CHANGED);
        assertThat(entry.entityType()).isEqualTo(AuditEntityType.USER);
        assertThat(entry.entityId()).isEqualTo(ENTITY);
        assertThat(entry.occurredAt()).isEqualTo(AT);
        assertThat(entry.previousValue()).containsExactly(Map.entry("role", "STANDARD"));
        assertThat(entry.newValue()).containsExactly(Map.entry("role", "ADMIN"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"password", "passwordHash", "password_hash", "token", "recoveryCode", "email", "content"})
    void aFieldOutsideTheClosedListOfTheActionIsRejected(String forbidden) {
        // Arrange
        Map<String, Object> values = Map.of(forbidden, "x");

        // Act / Assert
        assertThatThrownBy(() -> new AuditEntry(ID, ACTOR, AuditAction.PASSWORD_RESET_FORCED_BY_ADMIN,
                AuditEntityType.USER, ENTITY, AT, values, Map.of("passwordResetRequired", true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditEntry(ID, ACTOR, AuditAction.PASSWORD_RESET_FORCED_BY_ADMIN,
                AuditEntityType.USER, ENTITY, AT, Map.of("passwordResetRequired", false), values))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anActionCannotBeRecordedAgainstAnotherEntityType() {
        assertThatThrownBy(() -> new AuditEntry(ID, ACTOR, AuditAction.DOCUMENT_DELETED, AuditEntityType.USER,
                ENTITY, AT, Map.of(), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nestedStructuresAndLongTextAreRejectedSoNoEntityIsSerializedWholesale() {
        assertThatThrownBy(() -> new AuditEntry(ID, ACTOR, AuditAction.USER_ROLE_CHANGED, AuditEntityType.USER,
                ENTITY, AT, Map.of("role", Map.of("nested", "x")), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditEntry(ID, ACTOR, AuditAction.USER_ROLE_CHANGED, AuditEntityType.USER,
                ENTITY, AT, Map.of("role", "x".repeat(101)), Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theValuesAreDefensiveCopiesThatCannotBeModified() {
        // Arrange
        Map<String, Object> source = new HashMap<>();
        source.put("role", "STANDARD");
        AuditEntry entry = new AuditEntry(ID, ACTOR, AuditAction.USER_ROLE_CHANGED, AuditEntityType.USER, ENTITY, AT,
                source, Map.of("role", "ADMIN"));

        // Act
        source.put("role", "TAMPERED");

        // Assert
        assertThat(entry.previousValue()).containsEntry("role", "STANDARD");
        assertThatThrownBy(() -> entry.newValue().put("role", "TAMPERED"))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void everyActionAllowsOnlySafeStateIndicators() {
        for (AuditAction action : AuditAction.values()) {
            assertThat(action.allowedFields())
                    .as(action.name())
                    .noneMatch(f -> f.toLowerCase().contains("password") && !f.equals("passwordChanged")
                            && !f.equals("passwordResetRequired"))
                    .noneMatch(f -> f.toLowerCase().contains("hash") || f.toLowerCase().contains("token")
                            || f.toLowerCase().contains("secret") || f.toLowerCase().contains("content"));
        }
    }
}

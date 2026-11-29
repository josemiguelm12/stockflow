package com.stockflow.permission.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static com.stockflow.permission.domain.PermissionCode.PURCHASE_ORDER_CREATE;
import static com.stockflow.permission.domain.PermissionRequestStatus.PENDING;
import static com.stockflow.permission.domain.PermissionRequestStatus.REJECTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

/**
 * Regresiones de la auditoría A3 sobre el motivo de rechazo (dominio puro, sin Spring ni PostgreSQL).
 * H01: longitud máxima validada; H02: caracteres que PostgreSQL no puede almacenar.
 */
class RejectionReasonRegressionTest {

    /** Contrato: 1500 caracteres; deja holgura bajo los 2000 del aviso incluso con el texto de la plantilla. */
    private static final int MAX_REASON_LENGTH = 1500;
    private static final UUID REQUESTER = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID DECIDER = UUID.fromString("00000000-0000-0000-0000-0000000000b2");
    private static final Instant REQUESTED_AT = Instant.parse("2026-01-01T09:00:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2026-01-01T10:00:00Z");

    private static PermissionRequest pending() {
        return PermissionRequest.create(UUID.fromString("00000000-0000-0000-0000-000000000001"), REQUESTER,
                PURCHASE_ORDER_CREATE, REQUESTED_AT);
    }

    // ---- H01 ----

    @Test
    @DisplayName("H01: un motivo de exactamente la longitud máxima se acepta y se conserva completo")
    void h01_aReasonOfTheMaximumLengthIsAcceptedAndKeptWhole() {
        // Arrange
        PermissionRequest request = pending();
        String reason = "x".repeat(MAX_REASON_LENGTH);

        // Act
        request.reject(DECIDER, DECIDED_AT, reason);

        // Assert
        assertThat(request.status()).isEqualTo(REJECTED);
        assertThat(request.rejectionReason()).contains(reason);
    }

    @Test
    @DisplayName("H01: un motivo de longitud máxima + 1 se rechaza y la solicitud sigue PENDING")
    void h01_aReasonOneCharacterOverTheMaximumIsRefusedAndTheRequestStaysPending() {
        // Arrange
        PermissionRequest request = pending();
        String reason = "x".repeat(MAX_REASON_LENGTH + 1);

        // Act
        Throwable thrown = catchThrowable(() -> request.reject(DECIDER, DECIDED_AT, reason));

        // Assert
        assertThat(thrown).isInstanceOf(InvalidPermissionRequestException.class);
        assertThat(request.status()).isEqualTo(PENDING);
        assertThat(request.rejectionReason()).isEmpty();
    }

    // ---- H02 ----

    @Test
    @DisplayName("H02: un motivo corto con carácter NUL se rechaza y la solicitud sigue PENDING")
    void h02_aShortReasonContainingNulIsRefusedAndTheRequestStaysPending() {
        // Arrange
        PermissionRequest request = pending();
        String reason = "mal\u0000motivo";

        // Act
        Throwable thrown = catchThrowable(() -> request.reject(DECIDER, DECIDED_AT, reason));

        // Assert
        assertThat(thrown).isInstanceOf(InvalidPermissionRequestException.class)
                .hasMessage("rejectionReason contains invalid characters");
        assertThat(request.status()).isEqualTo(PENDING);
        assertThat(request.rejectionReason()).isEmpty();
    }

    @Test
    @DisplayName("H02: tildes, saltos de línea y tabulaciones siguen siendo motivos válidos")
    void h02_legitimateAccentsAndLineBreaksAreStillAccepted() {
        // Arrange
        PermissionRequest request = pending();
        String reason = "Justificación insuficiente:\r\n\t1) falta área\n2) ñandú – “comillas” 😀";

        // Act
        request.reject(DECIDER, DECIDED_AT, reason);

        // Assert
        assertThat(request.status()).isEqualTo(REJECTED);
        assertThat(request.rejectionReason()).contains(reason);
    }
}

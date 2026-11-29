package com.stockflow.inventory.application;

import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.inventory.domain.PurchaseOrder;
import com.stockflow.inventory.domain.PurchaseOrderStatus;
import com.stockflow.support.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.stockflow.inventory.domain.PurchaseOrderStatus.APPROVED;
import static com.stockflow.inventory.domain.PurchaseOrderStatus.CANCELLED;
import static com.stockflow.inventory.domain.PurchaseOrderStatus.DRAFT;
import static com.stockflow.inventory.domain.PurchaseOrderStatus.SUBMITTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Regresión H03 (auditoría A3): STANDARD solo envía y cancela órdenes propias; ADMIN conserva sus facultades y las
 * órdenes históricas sin propietario solo las opera un ADMIN. Casos de uso puros: sin Spring ni PostgreSQL.
 * El rechazo (403) no cambia estado ni fechas.
 */
class PurchaseOrderOwnershipRegressionTest {

    private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-00000000e001");
    private static final UUID OTHER_STANDARD = UUID.fromString("00000000-0000-0000-0000-00000000e002");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-00000000e003");
    private static final UUID SUPPLIER = UUID.fromString("00000000-0000-0000-0000-00000000e0a1");
    private static final Instant CREATED_AT = Instant.parse("2026-05-01T10:00:00Z");
    private static final Instant NOW = Instant.parse("2026-05-02T10:00:00Z");

    private final UserAdministrationRepository users = mock(UserAdministrationRepository.class);
    private final Orders orders = new Orders();
    private final SubmitPurchaseOrder submit = new SubmitPurchaseOrder(users, orders, new MutableClock(NOW));
    private final CancelPurchaseOrder cancel = new CancelPurchaseOrder(users, orders);

    @BeforeEach
    void actors() {
        when(users.find(any())).thenReturn(Optional.empty());
        user(OWNER, "STANDARD");
        user(OTHER_STANDARD, "STANDARD");
        user(ADMIN, "ADMIN");
    }

    // ---- submit ----

    @Test
    @DisplayName("H03: un STANDARD no puede enviar el borrador de otro; no cambia estado ni submitted_at")
    void h03_aStandardUserCannotSubmitAnotherUsersDraft() {
        // Arrange
        UUID id = orders.seed(DRAFT, OWNER);

        // Act
        Throwable thrown = catchThrowable(() -> submit.submit(OTHER_STANDARD, id));

        // Assert
        assertThat(thrown).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(orders.stored(id).status()).isEqualTo(DRAFT);
        assertThat(orders.stored(id).submittedAt()).isEmpty();
        assertThat(orders.saves).isZero();
    }

    @Test
    @DisplayName("H03: el propietario STANDARD sí envía su borrador")
    void h03_theOwnerSubmitsTheirOwnDraft() {
        // Arrange
        UUID id = orders.seed(DRAFT, OWNER);

        // Act
        submit.submit(OWNER, id);

        // Assert
        assertThat(orders.stored(id).status()).isEqualTo(SUBMITTED);
        assertThat(orders.stored(id).submittedAt()).contains(NOW);
    }

    @Test
    @DisplayName("H03: un ADMIN envía el borrador de cualquiera, incluso el histórico sin propietario")
    void h03_anAdminSubmitsOwnedAndOwnerlessDrafts() {
        // Arrange
        UUID owned = orders.seed(DRAFT, OWNER);
        UUID historical = orders.seed(DRAFT, null);

        // Act
        submit.submit(ADMIN, owned);
        submit.submit(ADMIN, historical);

        // Assert
        assertThat(orders.stored(owned).status()).isEqualTo(SUBMITTED);
        assertThat(orders.stored(historical).status()).isEqualTo(SUBMITTED);
    }

    @Test
    @DisplayName("H03: un STANDARD no puede enviar un borrador histórico sin propietario")
    void h03_aStandardUserCannotSubmitAnOwnerlessHistoricalDraft() {
        // Arrange
        UUID id = orders.seed(DRAFT, null);

        // Act
        Throwable thrown = catchThrowable(() -> submit.submit(OWNER, id));

        // Assert
        assertThat(thrown).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(orders.stored(id).status()).isEqualTo(DRAFT);
        assertThat(orders.stored(id).submittedAt()).isEmpty();
    }

    @Test
    @DisplayName("H03: el rechazo por propiedad precede al de estado (no revela el estado de órdenes ajenas)")
    void h03_ownershipIsCheckedBeforeTheOrderState() {
        // Arrange
        UUID id = orders.seed(SUBMITTED, OWNER);

        // Act
        Throwable thrown = catchThrowable(() -> submit.submit(OTHER_STANDARD, id));

        // Assert
        assertThat(thrown).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(orders.stored(id).status()).isEqualTo(SUBMITTED);
    }

    // ---- cancel ----

    @Test
    @DisplayName("H03: un STANDARD no puede cancelar el borrador de otro; la orden sigue en DRAFT")
    void h03_aStandardUserCannotCancelAnotherUsersDraft() {
        // Arrange
        UUID id = orders.seed(DRAFT, OWNER);

        // Act
        Throwable thrown = catchThrowable(() -> cancel.cancel(OTHER_STANDARD, id));

        // Assert
        assertThat(thrown).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(orders.stored(id).status()).isEqualTo(DRAFT);
        assertThat(orders.saves).isZero();
    }

    @Test
    @DisplayName("H03: el propietario STANDARD cancela su borrador; un ADMIN cancela cualquiera")
    void h03_theOwnerAndAnAdminCanCancelADraft() {
        // Arrange
        UUID owned = orders.seed(DRAFT, OWNER);
        UUID byAdmin = orders.seed(DRAFT, OWNER);
        UUID historical = orders.seed(DRAFT, null);

        // Act
        cancel.cancel(OWNER, owned);
        cancel.cancel(ADMIN, byAdmin);
        cancel.cancel(ADMIN, historical);

        // Assert
        assertThat(orders.stored(owned).status()).isEqualTo(CANCELLED);
        assertThat(orders.stored(byAdmin).status()).isEqualTo(CANCELLED);
        assertThat(orders.stored(historical).status()).isEqualTo(CANCELLED);
    }

    @Test
    @DisplayName("H03: un STANDARD no puede cancelar un borrador histórico sin propietario")
    void h03_aStandardUserCannotCancelAnOwnerlessHistoricalDraft() {
        // Arrange
        UUID id = orders.seed(DRAFT, null);

        // Act
        Throwable thrown = catchThrowable(() -> cancel.cancel(OWNER, id));

        // Assert
        assertThat(thrown).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(orders.stored(id).status()).isEqualTo(DRAFT);
    }

    @Test
    @DisplayName("H03: la restricción previa se conserva: un STANDARD, incluso propietario, no cancela órdenes ya enviadas")
    void h03_theExistingRuleStillBlocksStandardFromCancellingNonDraftOrders() {
        // Arrange
        UUID submitted = orders.seed(SUBMITTED, OWNER);
        UUID approved = orders.seed(APPROVED, OWNER);

        // Act
        Throwable onSubmitted = catchThrowable(() -> cancel.cancel(OWNER, submitted));
        Throwable onApproved = catchThrowable(() -> cancel.cancel(OWNER, approved));

        // Assert
        assertThat(onSubmitted).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(onApproved).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThat(orders.stored(submitted).status()).isEqualTo(SUBMITTED);
        assertThat(orders.stored(approved).status()).isEqualTo(APPROVED);
    }

    private void user(UUID id, String role) {
        when(users.find(id)).thenReturn(Optional.of(new ManagedUser(id, id + "@example.test", role, "ACTIVE", true)));
    }

    /** Repositorio en memoria mínimo; {@code saves} cuenta escrituras para probar que un rechazo no persiste nada. */
    private static final class Orders implements PurchaseOrderRepository {

        private final Map<UUID, PurchaseOrder> rows = new HashMap<>();
        private int saves;

        UUID seed(PurchaseOrderStatus status, UUID owner) {
            UUID id = UUID.randomUUID();
            rows.put(id, PurchaseOrder.restore(id, SUPPLIER, owner, status, CREATED_AT, null, null));
            return id;
        }

        PurchaseOrder stored(UUID id) {
            return rows.get(id);
        }

        @Override
        public void save(PurchaseOrder order) {
            saves++;
            rows.put(order.id(), order);
        }

        @Override
        public Optional<PurchaseOrder> findById(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public Optional<PurchaseOrder> lockById(UUID id) {
            return findById(id);
        }
    }
}

package com.stockflow.inventory.application;

import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.inventory.domain.PurchaseOrder;
import com.stockflow.inventory.domain.PurchaseOrderStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PurchaseOrderQueryUseCasesTest {

    private final UserAdministrationRepository users = mock(UserAdministrationRepository.class);
    private final PurchaseOrderQueries queries = mock(PurchaseOrderQueries.class);
    private final PurchaseOrderRepository orders = mock(PurchaseOrderRepository.class);
    private final ListPurchaseOrders list = new ListPurchaseOrders(users, queries);
    private final GetPurchaseOrder get = new GetPurchaseOrder(users, orders);

    private UUID actor(String role, String status) {
        UUID id = UUID.randomUUID();
        ManagedUser user = new ManagedUser(id, "user@example.test", role, status, true);
        when(users.find(id)).thenReturn(Optional.of(user));
        return id;
    }

    private UUID order(UUID owner) {
        UUID id = UUID.randomUUID();
        when(orders.findById(id)).thenReturn(Optional.of(PurchaseOrder.restore(id, null, owner,
                PurchaseOrderStatus.DRAFT, Instant.EPOCH, null, null)));
        return id;
    }

    @Test
    void aStandardListsOnlyItsOwnOrdersAndAnAdminAll() {
        UUID standard = actor("STANDARD", "ACTIVE");
        UUID admin = actor("ADMIN", "ACTIVE");

        list.list(standard, "DRAFT", 1, 10);
        list.list(admin, null, 0, 20);

        verify(queries).page(standard, PurchaseOrderStatus.DRAFT, 10, 10L);
        verify(queries).page(null, null, 20, 0L);
    }

    @Test
    void totalsAndPagesAreComputed() {
        UUID admin = actor("ADMIN", "ACTIVE");
        when(queries.count(null, null)).thenReturn(21L);
        when(queries.page(null, null, 10, 0L)).thenReturn(List.of());

        assertThat(list.list(admin, "", 0, 10).totalPages()).isEqualTo(3);
    }

    @Test
    void invalidFiltersAndPagesAreRejected() {
        UUID admin = actor("ADMIN", "ACTIVE");

        assertThatThrownBy(() -> list.list(admin, "draft", 0, 10)).isInstanceOf(InvalidPurchaseOrderQueryException.class);
        assertThatThrownBy(() -> list.list(admin, " ", 0, 10)).isInstanceOf(InvalidPurchaseOrderQueryException.class);
        assertThatThrownBy(() -> list.list(admin, null, -1, 10)).isInstanceOf(InvalidPurchaseOrderQueryException.class);
        assertThatThrownBy(() -> list.list(admin, null, 0, 0)).isInstanceOf(InvalidPurchaseOrderQueryException.class);
        assertThatThrownBy(() -> list.list(admin, null, 0, 101)).isInstanceOf(InvalidPurchaseOrderQueryException.class);
        verifyNoInteractions(queries);
        list.list(admin, null, 0, 100);
    }

    @Test
    void aDisabledActorSeesNothing() {
        UUID disabled = actor("ADMIN", "DISABLED");

        assertThatThrownBy(() -> list.list(disabled, null, 0, 10))
                .isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThatThrownBy(() -> get.get(disabled, UUID.randomUUID()))
                .isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        verifyNoInteractions(queries, orders);
    }

    @Test
    void aStandardReadsItsOwnOrderButNeverAForeignOrOwnerlessOne() {
        UUID standard = actor("STANDARD", "ACTIVE");
        UUID own = order(standard);
        UUID foreign = order(UUID.randomUUID());
        UUID historical = order(null);

        assertThat(get.get(standard, own).id()).isEqualTo(own);
        assertThatThrownBy(() -> get.get(standard, foreign)).isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
        assertThatThrownBy(() -> get.get(standard, historical))
                .isInstanceOf(PurchaseOrderActorNotAuthorizedException.class);
    }

    @Test
    void anAdminReadsAnyOrderAndAMissingOneIsNotFound() {
        UUID admin = actor("ADMIN", "ACTIVE");
        UUID historical = order(null);

        assertThat(get.get(admin, historical).ownerId()).isEmpty();
        when(orders.findById(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> get.get(admin, UUID.randomUUID())).isInstanceOf(PurchaseOrderNotFoundException.class);
    }
}

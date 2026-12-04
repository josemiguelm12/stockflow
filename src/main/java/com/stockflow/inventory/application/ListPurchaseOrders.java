package com.stockflow.inventory.application;

import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.inventory.domain.PurchaseOrder;
import com.stockflow.inventory.domain.PurchaseOrderStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Listado paginado. Un ADMIN activo ve todas las órdenes; un STANDARD activo solo las que le pertenecen, de modo que
 * las históricas sin propietario no aparecen para él. El alcance sale del rol persistido, nunca de la petición.
 */
@Service
public class ListPurchaseOrders {

    static final int MAX_PAGE_SIZE = 100;

    public record Page(List<PurchaseOrder> items, int page, int size, long totalElements, long totalPages) {
    }

    private final UserAdministrationRepository users;
    private final PurchaseOrderQueries queries;

    ListPurchaseOrders(UserAdministrationRepository users, PurchaseOrderQueries queries) {
        this.users = users;
        this.queries = queries;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(UUID actorId, String status, int page, int size) {
        ManagedUser actor = PurchaseOrderActors.requireActiveUser(users, actorId);
        if (page < 0) {
            throw new InvalidPurchaseOrderQueryException("page", "must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPurchaseOrderQueryException("size", "must be between 1 and " + MAX_PAGE_SIZE);
        }
        PurchaseOrderStatus filter = parse(status);
        UUID owner = PurchaseOrderActors.isAdmin(actor) ? null : actor.id();
        long total = queries.count(owner, filter);
        List<PurchaseOrder> items = queries.page(owner, filter, size, (long) page * size);
        return new Page(items, page, size, total, total == 0 ? 0 : (total + size - 1) / size);
    }

    private static PurchaseOrderStatus parse(String status) {
        if (status == null || status.isEmpty()) {
            return null;
        }
        return Arrays.stream(PurchaseOrderStatus.values())
                .filter(value -> value.name().equals(status))
                .findFirst()
                .orElseThrow(() -> new InvalidPurchaseOrderQueryException("status", "unknown status"));
    }
}

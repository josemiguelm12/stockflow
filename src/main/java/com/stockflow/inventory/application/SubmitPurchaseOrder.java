package com.stockflow.inventory.application;

import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.inventory.domain.PurchaseOrder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.UUID;

/**
 * P3-F1: un STANDARD o ADMIN activo envía una orden ({@code DRAFT -> SUBMITTED}); la orden debe tener proveedor.
 * H03: un STANDARD solo envía las órdenes de las que es propietario; un ADMIN, cualquiera.
 */
@Service
public class SubmitPurchaseOrder {

    private final UserAdministrationRepository users;
    private final PurchaseOrderRepository orders;
    private final Clock clock;

    SubmitPurchaseOrder(UserAdministrationRepository users, PurchaseOrderRepository orders, Clock clock) {
        this.users = users;
        this.orders = orders;
        this.clock = clock;
    }

    /** El bloqueo de fila serializa transiciones concurrentes: quien espera relee el estado ya cambiado. */
    @Transactional
    public void submit(UUID actorId, UUID orderId) {
        ManagedUser actor = PurchaseOrderActors.requireActiveUser(users, actorId);
        PurchaseOrder order = orders.lockById(orderId).orElseThrow(PurchaseOrderNotFoundException::new);
        PurchaseOrderActors.requireOwnerOrAdmin(actor, order);
        order.submit(clock.instant());
        orders.save(order);
    }
}

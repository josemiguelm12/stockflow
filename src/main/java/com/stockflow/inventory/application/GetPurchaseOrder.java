package com.stockflow.inventory.application;

import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.identity.application.UserAdministrationRepository.ManagedUser;
import com.stockflow.inventory.domain.PurchaseOrder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Detalle de una orden: un ADMIN activo cualquiera; un STANDARD solo las propias (nunca una sin propietario). */
@Service
public class GetPurchaseOrder {

    private final UserAdministrationRepository users;
    private final PurchaseOrderRepository orders;

    GetPurchaseOrder(UserAdministrationRepository users, PurchaseOrderRepository orders) {
        this.users = users;
        this.orders = orders;
    }

    @Transactional(readOnly = true)
    public PurchaseOrder get(UUID actorId, UUID orderId) {
        ManagedUser actor = PurchaseOrderActors.requireActiveUser(users, actorId);
        PurchaseOrder order = orders.findById(orderId).orElseThrow(PurchaseOrderNotFoundException::new);
        PurchaseOrderActors.requireOwnerOrAdmin(actor, order);
        return order;
    }
}

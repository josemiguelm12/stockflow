package com.stockflow.inventory.adapter.in.web;

import com.stockflow.identity.application.AuthenticatedUser;
import com.stockflow.inventory.application.GetPurchaseOrder;
import com.stockflow.inventory.application.ListPurchaseOrders;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Consultas de órdenes; el alcance (todas o propias) lo fija el caso de uso con el actor del Bearer. */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/purchase-orders")
class PurchaseOrderQueryController {

    record PageResponse(List<PurchaseOrderResponse> items, int page, int size, long totalElements, long totalPages) {
    }

    private final ListPurchaseOrders listPurchaseOrders;
    private final GetPurchaseOrder getPurchaseOrder;

    PurchaseOrderQueryController(ListPurchaseOrders listPurchaseOrders, GetPurchaseOrder getPurchaseOrder) {
        this.listPurchaseOrders = listPurchaseOrders;
        this.getPurchaseOrder = getPurchaseOrder;
    }

    @GetMapping
    PageResponse list(Authentication authentication, @RequestParam(required = false) String status,
                      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        ListPurchaseOrders.Page result = listPurchaseOrders.list(actor(authentication), status, page, size);
        return new PageResponse(result.items().stream().map(PurchaseOrderResponse::from).toList(), result.page(),
                result.size(), result.totalElements(), result.totalPages());
    }

    @GetMapping("/{id}")
    PurchaseOrderResponse get(Authentication authentication, @PathVariable UUID id) {
        return PurchaseOrderResponse.from(getPurchaseOrder.get(actor(authentication), id));
    }

    private static UUID actor(Authentication authentication) {
        return ((AuthenticatedUser) authentication.getPrincipal()).userId();
    }
}

package com.stockflow.inventory.adapter.in.web;

import com.stockflow.inventory.domain.PurchaseOrder;

import java.time.Instant;
import java.util.UUID;

/** Datos de la orden; {@code ownerId} y las fechas son nulos en las históricas. */
record PurchaseOrderResponse(UUID id, UUID supplierId, UUID ownerId, String status, Instant createdAt,
                             Instant submittedAt, Instant approvedAt) {

    static PurchaseOrderResponse from(PurchaseOrder order) {
        return new PurchaseOrderResponse(order.id(), order.supplierId().orElse(null), order.ownerId().orElse(null),
                order.status().name(), order.createdAt(), order.submittedAt().orElse(null),
                order.approvedAt().orElse(null));
    }
}

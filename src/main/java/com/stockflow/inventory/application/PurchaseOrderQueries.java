package com.stockflow.inventory.application;

import com.stockflow.inventory.domain.PurchaseOrder;
import com.stockflow.inventory.domain.PurchaseOrderStatus;

import java.util.List;
import java.util.UUID;

/** Consultas paginadas de órdenes. Un filtro nulo no restringe; con propietario, las históricas quedan excluidas. */
public interface PurchaseOrderQueries {

    /** Ordenadas por created_at DESC, id DESC. */
    List<PurchaseOrder> page(UUID ownerId, PurchaseOrderStatus status, int limit, long offset);

    long count(UUID ownerId, PurchaseOrderStatus status);
}

package com.stockflow.permission.application;

import com.stockflow.permission.domain.PermissionRequest;
import com.stockflow.permission.domain.PermissionRequestStatus;

import java.util.List;
import java.util.UUID;

/** Historial paginado de solicitudes. Un filtro nulo no restringe. */
public interface PermissionRequestQueries {

    /** Ordenadas por requested_at DESC, id DESC. */
    List<PermissionRequest> page(UUID requesterId, PermissionRequestStatus status, int limit, long offset);

    long count(UUID requesterId, PermissionRequestStatus status);
}

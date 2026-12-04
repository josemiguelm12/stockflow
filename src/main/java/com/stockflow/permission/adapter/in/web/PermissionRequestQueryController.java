package com.stockflow.permission.adapter.in.web;

import com.stockflow.identity.application.AuthenticatedUser;
import com.stockflow.permission.application.ListPermissionRequests;
import com.stockflow.permission.domain.PermissionRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Historial de solicitudes; el alcance lo fija el caso de uso con el actor del Bearer. */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@RequestMapping("/api/v1/permission-requests")
class PermissionRequestQueryController {

    record Item(UUID id, UUID requestedBy, String permissionCode, String status, Instant requestedAt, UUID decidedBy,
                Instant decidedAt, String rejectionReason, Instant appliedAt) {

        static Item from(PermissionRequest r) {
            return new Item(r.id(), r.requestedBy(), r.permissionCode().name(), r.status().name(), r.requestedAt(),
                    r.decidedBy().orElse(null), r.decidedAt().orElse(null), r.rejectionReason().orElse(null),
                    r.appliedAt().orElse(null));
        }
    }

    record PageResponse(List<Item> items, int page, int size, long totalElements, long totalPages) {

        /** Spring registra la respuesta en DEBUG: sin motivos. */
        @Override
        public String toString() {
            return "PageResponse[page=" + page + ", size=" + size + ", totalElements=" + totalElements + "]";
        }
    }

    private final ListPermissionRequests listPermissionRequests;

    PermissionRequestQueryController(ListPermissionRequests listPermissionRequests) {
        this.listPermissionRequests = listPermissionRequests;
    }

    @GetMapping
    PageResponse list(Authentication authentication, @RequestParam(defaultValue = "false") boolean mine,
                      @RequestParam(required = false) String status, @RequestParam(defaultValue = "0") int page,
                      @RequestParam(defaultValue = "20") int size) {
        UUID actor = ((AuthenticatedUser) authentication.getPrincipal()).userId();
        ListPermissionRequests.Page result = listPermissionRequests.list(actor, mine, status, page, size);
        return new PageResponse(result.items().stream().map(Item::from).toList(), result.page(), result.size(),
                result.totalElements(), result.totalPages());
    }
}

package com.stockflow.permission.application;

import com.stockflow.identity.application.UserAdministrationRepository;
import com.stockflow.permission.domain.PermissionRequest;
import com.stockflow.permission.domain.PermissionRequestStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Historial de solicitudes en cualquier estado. Un STANDARD activo solo ve las suyas; un ADMIN activo ve todas o, con
 * {@code mine}, solo las propias.
 */
@Service
public class ListPermissionRequests {

    static final int MAX_PAGE_SIZE = 100;

    public record Page(List<PermissionRequest> items, int page, int size, long totalElements, long totalPages) {
    }

    private final UserAdministrationRepository users;
    private final PermissionRequestQueries queries;

    ListPermissionRequests(UserAdministrationRepository users, PermissionRequestQueries queries) {
        this.users = users;
        this.queries = queries;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page list(UUID actorId, boolean mine, String status, int page, int size) {
        String role = users.find(actorId)
                .filter(actor -> "ACTIVE".equals(actor.accountStatus()))
                .map(UserAdministrationRepository.ManagedUser::role)
                .filter(value -> "ADMIN".equals(value) || "STANDARD".equals(value))
                .orElseThrow(PermissionActorNotAuthorizedException::new);
        if (page < 0) {
            throw new InvalidPermissionQueryException("page", "must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPermissionQueryException("size", "must be between 1 and " + MAX_PAGE_SIZE);
        }
        PermissionRequestStatus filter = parse(status);
        UUID requester = "ADMIN".equals(role) && !mine ? null : actorId;
        long total = queries.count(requester, filter);
        List<PermissionRequest> items = queries.page(requester, filter, size, (long) page * size);
        return new Page(items, page, size, total, total == 0 ? 0 : (total + size - 1) / size);
    }

    private static PermissionRequestStatus parse(String status) {
        if (status == null || status.isEmpty()) {
            return null;
        }
        return Arrays.stream(PermissionRequestStatus.values())
                .filter(value -> value.name().equals(status))
                .findFirst()
                .orElseThrow(() -> new InvalidPermissionQueryException("status", "unknown status"));
    }
}

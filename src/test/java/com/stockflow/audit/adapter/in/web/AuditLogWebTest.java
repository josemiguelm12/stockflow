package com.stockflow.audit.adapter.in.web;

import com.stockflow.audit.application.AuditAccessDeniedException;
import com.stockflow.audit.application.InvalidAuditQueryException;
import com.stockflow.audit.application.ListAuditLogs;
import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import com.stockflow.identity.application.AuthenticateSession;
import com.stockflow.identity.application.AuthenticatedUser;
import com.stockflow.shared.config.SecurityConfig;
import com.stockflow.support.WebTestClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AuditLogController.class)
@Import({SecurityConfig.class, WebTestClock.class})
@TestPropertySource(properties = {
        "stockflow.cors.allowed-origins=http://localhost:4200",
        "stockflow.rate-limit.global-per-minute=100000"
})
class AuditLogWebTest {

    private static final UUID ADMIN_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-0000000a4601");
    private static final UUID STANDARD_ID = UUID.fromString("bbbbbbbb-0000-0000-0000-0000000a4602");
    private static final String URL = "/api/v1/admin/audit-logs";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ListAuditLogs listAuditLogs;
    @MockitoBean
    private AuthenticateSession authenticateSession;

    @BeforeEach
    void sessions() {
        when(authenticateSession.authenticate("admin-token")).thenReturn(Optional.of(
                new AuthenticatedUser(ADMIN_ID, "admin@example.test", "ADMIN", UUID.randomUUID())));
        when(authenticateSession.authenticate("standard-token")).thenReturn(Optional.of(
                new AuthenticatedUser(STANDARD_ID, "user@example.test", "STANDARD", UUID.randomUUID())));
    }

    @Test
    void anAnonymousRequestGets401AndNeverReachesTheUseCase() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());

        verifyNoInteractions(listAuditLogs);
    }

    @Test
    void aStandardUserGets403AndNeverReachesTheUseCase() throws Exception {
        mvc.perform(get(URL).header("Authorization", "Bearer standard-token")).andExpect(status().isForbidden());

        verifyNoInteractions(listAuditLogs);
    }

    @Test
    void anAdminGetsThePageWithEveryFieldOfTheRecord() throws Exception {
        // Arrange
        UUID id = UUID.fromString("00000000-0000-0000-0000-0000000a4611");
        UUID entity = UUID.fromString("00000000-0000-0000-0000-0000000a4612");
        AuditEntry entry = new AuditEntry(id, ADMIN_ID, AuditAction.USER_ROLE_CHANGED, AuditEntityType.USER, entity,
                Instant.parse("2026-03-05T10:00:00Z"), Map.of("role", "STANDARD"), Map.of("role", "ADMIN"));
        when(listAuditLogs.list(eq(ADMIN_ID), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new ListAuditLogs.Page(List.of(entry), 0, 20, 1, 1));

        // Act / Assert
        mvc.perform(get(URL).header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(id.toString()))
                .andExpect(jsonPath("$.items[0].userId").value(ADMIN_ID.toString()))
                .andExpect(jsonPath("$.items[0].action").value("USER_ROLE_CHANGED"))
                .andExpect(jsonPath("$.items[0].entityType").value("USER"))
                .andExpect(jsonPath("$.items[0].entityId").value(entity.toString()))
                .andExpect(jsonPath("$.items[0].occurredAt").value("2026-03-05T10:00:00Z"))
                .andExpect(jsonPath("$.items[0].previousValue.role").value("STANDARD"))
                .andExpect(jsonPath("$.items[0].newValue.role").value("ADMIN"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void theFiltersAndPaginationReachTheUseCaseAsReceivedAndTheActorComesFromTheSession() throws Exception {
        // Arrange
        UUID user = UUID.fromString("00000000-0000-0000-0000-0000000a4613");
        when(listAuditLogs.list(any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(new ListAuditLogs.Page(List.of(), 2, 5, 0, 0));

        // Act
        mvc.perform(get(URL).header("Authorization", "Bearer admin-token")
                        .param("userId", user.toString()).param("entityType", "DOCUMENT")
                        .param("desde", "2026-03-05").param("hasta", "2026-03-06")
                        .param("page", "2").param("size", "5")
                        // un userId extra con otro nombre jamás sustituye al actor de la sesión
                        .param("actorId", UUID.randomUUID().toString()))
                .andExpect(status().isOk());

        // Assert
        verify(listAuditLogs).list(ADMIN_ID, user.toString(), "DOCUMENT", "2026-03-05", "2026-03-06", 2, 5);
    }

    @Test
    void anInvalidFilterIsA400() throws Exception {
        when(listAuditLogs.list(any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new InvalidAuditQueryException("entityType", "must be one of PERMISSION_REQUEST, DOCUMENT, USER"));

        mvc.perform(get(URL).header("Authorization", "Bearer admin-token").param("entityType", "X"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("entityType"));
    }

    @Test
    void aMalformedPageNumberIsA400() throws Exception {
        mvc.perform(get(URL).header("Authorization", "Bearer admin-token").param("page", "abc"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(listAuditLogs);
    }

    @Test
    void theUseCaseRejectionOfANonAdminIsA403() throws Exception {
        // Arrange: el rol del token es ADMIN pero la base ya no lo confirma (degradado entre medias)
        when(listAuditLogs.list(any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenThrow(new AuditAccessDeniedException());

        mvc.perform(get(URL).header("Authorization", "Bearer admin-token")).andExpect(status().isForbidden());
    }

    @Test
    void thereIsNoEndpointToModifyTheHistory() throws Exception {
        String id = UUID.randomUUID().toString();
        String token = "Bearer admin-token";

        mvc.perform(post(URL).header("Authorization", token)).andExpect(status().is4xxClientError());
        mvc.perform(put(URL + "/" + id).header("Authorization", token)).andExpect(status().is4xxClientError());
        mvc.perform(patch(URL + "/" + id).header("Authorization", token)).andExpect(status().is4xxClientError());
        mvc.perform(delete(URL + "/" + id).header("Authorization", token)).andExpect(status().is4xxClientError());
        mvc.perform(delete(URL).header("Authorization", token)).andExpect(status().is4xxClientError());

        verifyNoInteractions(listAuditLogs);
    }
}

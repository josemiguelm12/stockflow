package com.stockflow.audit;

import com.stockflow.audit.application.ListAuditLogs;
import com.stockflow.document.application.DeleteDocument;
import com.stockflow.document.application.DocumentContentStorage;
import com.stockflow.document.application.UploadDocument;
import com.stockflow.document.domain.Document;
import com.stockflow.identity.application.ChangeUserRole;
import com.stockflow.identity.application.ChangeUserStatus;
import com.stockflow.identity.application.ForcePasswordReset;
import com.stockflow.identity.application.PasswordResetTokenRepository;
import com.stockflow.identity.application.ResetPassword;
import com.stockflow.identity.domain.ActivationToken;
import com.stockflow.permission.application.ApprovePermissionRequest;
import com.stockflow.permission.application.RejectPermissionRequest;
import com.stockflow.support.AbstractPostgresIT;
import com.stockflow.support.MutableClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A4 contra PostgreSQL real: los nueve eventos se persisten con JSONB y UTC, la auditoría es atómica con la operación
 * (si falla, se revierte el cambio de negocio y se compensa el archivo), la tabla es append-only, el historial sobrevive
 * al borrado de las entidades y la consulta HTTP respeta autorización y filtros.
 */
@TestPropertySource(properties = "stockflow.documents.storage-path=target/audit-it-documents")
class AuditPersistenceIT extends AbstractPostgresIT {

    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000a4701");
    private static final UUID STANDARD = UUID.fromString("00000000-0000-0000-0000-0000000a4702");
    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-0000000a4703");
    private static final UUID REQUEST_A = UUID.fromString("00000000-0000-0000-0000-0000000b4701");
    private static final UUID REQUEST_B = UUID.fromString("00000000-0000-0000-0000-0000000b4702");
    private static final String PASSWORD = "Adm1n-Passw0rd-it";
    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");

    private static final String INSERT_USER = """
            INSERT INTO users (id, email_normalized, password_hash, role, account_status, activation_completed_at,
                               created_at, updated_at)
            VALUES (?, ?, ?, ?, 'ACTIVE', now(), now(), now())
            """;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private MutableClock clock;
    @Autowired
    private ApprovePermissionRequest approve;
    @Autowired
    private RejectPermissionRequest reject;
    @Autowired
    private UploadDocument upload;
    @Autowired
    private DeleteDocument deleteDocument;
    @Autowired
    private ChangeUserRole changeRole;
    @Autowired
    private ChangeUserStatus changeStatus;
    @Autowired
    private ForcePasswordReset forceReset;
    @Autowired
    private ResetPassword resetPassword;
    @Autowired
    private PasswordResetTokenRepository resetTokens;
    @Autowired
    private ListAuditLogs listAuditLogs;
    @MockitoSpyBean
    private DocumentContentStorage storage;

    @BeforeEach
    void seed() {
        String hash = new BCryptPasswordEncoder().encode(PASSWORD);
        jdbc.update(INSERT_USER, ADMIN, "audit-it-admin@example.test", hash, "ADMIN");
        jdbc.update(INSERT_USER, STANDARD, "audit-it-standard@example.test", hash, "STANDARD");
        jdbc.update(INSERT_USER, TARGET, "audit-it-target@example.test", hash, "STANDARD");
        for (UUID id : List.of(REQUEST_A, REQUEST_B)) {
            jdbc.update("""
                    INSERT INTO permission_requests (id, requested_by, permission_code, status, requested_at)
                    VALUES (?, ?, 'PURCHASE_ORDER_CREATE', 'PENDING', TIMESTAMPTZ '2025-12-01 09:00:00+00')
                    """, id, STANDARD);
        }
    }

    @AfterEach
    void dropFailureInjection() {
        jdbc.execute("ALTER TABLE audit_logs DROP CONSTRAINT IF EXISTS ck_it_force_audit_failure");
    }

    private void breakAuditInserts() {
        // NOT VALID: no revisa filas viejas pero sí rechaza toda inserción nueva, así que la auditoría falla de verdad.
        jdbc.execute("ALTER TABLE audit_logs ADD CONSTRAINT ck_it_force_audit_failure CHECK (false) NOT VALID");
    }

    private long auditCount() {
        return jdbc.queryForObject("SELECT count(*) FROM audit_logs", Long.class);
    }

    // ---- los nueve eventos, persistidos y consultados ----

    @Test
    void allNineEventsArePersistedWithTheirActorEntityUtcTimestampAndBeforeAfterValues() {
        // Arrange / Act
        approve.approve(ADMIN, REQUEST_A);
        reject.reject(ADMIN, REQUEST_B, "Justified rejection");
        Document document = upload.upload(STANDARD, new UploadDocument.Upload("a.pdf", "application/pdf", 3,
                new ByteArrayInputStream(new byte[]{1, 2, 3})));
        deleteDocument.delete(STANDARD, document.id());
        changeRole.change(ADMIN, TARGET, "ADMIN");
        changeStatus.change(ADMIN, STANDARD, "DISABLED");
        changeStatus.change(ADMIN, STANDARD, "ACTIVE");
        forceReset.force(ADMIN, TARGET);
        String rawToken = "it-recovery-token-" + UUID.randomUUID();
        resetTokens.insert(UUID.randomUUID(), TARGET, ActivationToken.hash(rawToken), Instant.now().plusSeconds(600));
        resetPassword.reset(rawToken, "N3w-Passw0rd-it!");

        // Assert
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT action, actor_user_id, entity_type, entity_id, previous_value::text AS previous,
                       new_value::text AS new_value, occurred_at
                FROM audit_logs ORDER BY occurred_at, action
                """);
        assertThat(rows).extracting(r -> r.get("action")).containsExactlyInAnyOrder(
                "PERMISSION_REQUEST_APPROVED", "PERMISSION_REQUEST_REJECTED", "DOCUMENT_UPLOADED",
                "DOCUMENT_DELETED", "USER_ROLE_CHANGED", "USER_DEACTIVATED", "USER_REACTIVATED",
                "PASSWORD_RESET_FORCED_BY_ADMIN", "PASSWORD_RESET_COMPLETED_BY_SELF");
        assertThat(rows).allSatisfy(r -> assertThat(r.get("occurred_at")).isNotNull());

        Map<String, Object> approved = row(rows, "PERMISSION_REQUEST_APPROVED");
        assertThat(approved).containsEntry("actor_user_id", ADMIN).containsEntry("entity_id", REQUEST_A)
                .containsEntry("entity_type", "PERMISSION_REQUEST");
        assertThat(approved.get("previous").toString()).contains("\"status\": \"PENDING\"");
        assertThat(approved.get("new_value").toString()).contains("\"status\": \"APPLIED\"");

        Map<String, Object> uploaded = row(rows, "DOCUMENT_UPLOADED");
        assertThat(uploaded).containsEntry("entity_id", document.id()).containsEntry("actor_user_id", STANDARD);
        assertThat(uploaded.get("previous").toString()).contains("\"exists\": false");

        Map<String, Object> self = row(rows, "PASSWORD_RESET_COMPLETED_BY_SELF");
        assertThat(self).containsEntry("actor_user_id", TARGET).containsEntry("entity_id", TARGET);
        Map<String, Object> forced = row(rows, "PASSWORD_RESET_FORCED_BY_ADMIN");
        assertThat(forced).containsEntry("actor_user_id", ADMIN).containsEntry("entity_id", TARGET);

        // Nada sensible en toda la tabla: ni la contraseña, ni el token, ni ningún hash bcrypt.
        String everything = jdbc.queryForObject("SELECT string_agg(row_to_json(a)::text, ' ') FROM audit_logs a",
                String.class);
        assertThat(everything).doesNotContain("N3w-Passw0rd-it!", rawToken, ActivationToken.hash(rawToken), "$2a$",
                "$2b$", "a.pdf", document.storageKey().toString());
    }

    private static Map<String, Object> row(List<Map<String, Object>> rows, String action) {
        return rows.stream().filter(r -> action.equals(r.get("action"))).findFirst().orElseThrow();
    }

    // ---- atomicidad: si la auditoría falla se revierte el cambio de negocio ----

    @Test
    void ifTheAuditWriteFailsTheApprovalIsRolledBackAndNoPermissionIsGranted() {
        breakAuditInserts();

        assertThatThrownBy(() -> approve.approve(ADMIN, REQUEST_A)).isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject("SELECT status FROM permission_requests WHERE id = ?", String.class, REQUEST_A))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM user_permissions", Long.class)).isZero();
        assertThat(auditCount()).isZero();
    }

    @Test
    void ifTheAuditWriteFailsTheRejectionIsRolledBack() {
        breakAuditInserts();

        assertThatThrownBy(() -> reject.reject(ADMIN, REQUEST_A, "reason")).isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject("SELECT status FROM permission_requests WHERE id = ?", String.class, REQUEST_A))
                .isEqualTo("PENDING");
    }

    @Test
    void ifTheAuditWriteFailsTheRoleChangeAndTheDeactivationAreRolledBack() {
        breakAuditInserts();

        assertThatThrownBy(() -> changeRole.change(ADMIN, TARGET, "ADMIN")).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> changeStatus.change(ADMIN, TARGET, "DISABLED")).isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForMap("SELECT role, account_status FROM users WHERE id = ?", TARGET))
                .containsEntry("role", "STANDARD").containsEntry("account_status", "ACTIVE");
    }

    @Test
    void ifTheAuditWriteFailsTheForcedResetLeavesNoFlagTokenOrQueuedEmail() {
        breakAuditInserts();

        assertThatThrownBy(() -> forceReset.force(ADMIN, TARGET)).isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject("SELECT password_reset_required FROM users WHERE id = ?", Boolean.class, TARGET))
                .isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM one_time_tokens WHERE user_id = ?", Long.class, TARGET))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM outbound_emails", Long.class)).isZero();
    }

    @Test
    void ifTheAuditWriteFailsTheSelfServiceResetKeepsTheOldPasswordAndTheTokenUsable() {
        // Arrange
        String rawToken = "it-recovery-token-" + UUID.randomUUID();
        resetTokens.insert(UUID.randomUUID(), TARGET, ActivationToken.hash(rawToken), Instant.now().plusSeconds(600));
        String hashBefore = jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, TARGET);
        breakAuditInserts();

        // Act
        assertThatThrownBy(() -> resetPassword.reset(rawToken, "N3w-Passw0rd-it!")).isInstanceOf(DataAccessException.class);

        // Assert
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id = ?", String.class, TARGET))
                .isEqualTo(hashBefore);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM one_time_tokens WHERE user_id = ? AND consumed_at IS NULL", Long.class, TARGET))
                .isEqualTo(1L);
    }

    @Test
    void ifTheAuditWriteFailsTheUploadLeavesNoRowAndTheStoredFileIsCompensated() throws Exception {
        breakAuditInserts();

        assertThatThrownBy(() -> upload.upload(STANDARD, new UploadDocument.Upload("a.pdf", "application/pdf", 3,
                new ByteArrayInputStream(new byte[]{1, 2, 3})))).isInstanceOf(DataAccessException.class);

        assertThat(jdbc.queryForObject("SELECT count(*) FROM documents", Long.class)).isZero();
        ArgumentCaptor<UUID> key = ArgumentCaptor.forClass(UUID.class);
        verify(storage).store(key.capture(), any());
        assertThat(storage.exists(key.getValue())).as("physical file removed after rollback").isFalse();
    }

    @Test
    void ifTheAuditWriteFailsTheLogicalDeletionIsRolledBack() {
        // Arrange
        Document document = upload.upload(STANDARD, new UploadDocument.Upload("a.pdf", "application/pdf", 3,
                new ByteArrayInputStream(new byte[]{1, 2, 3})));
        breakAuditInserts();

        // Act
        assertThatThrownBy(() -> deleteDocument.delete(STANDARD, document.id())).isInstanceOf(DataAccessException.class);

        // Assert
        assertThat(jdbc.queryForObject("SELECT deleted_at FROM documents WHERE id = ?", Object.class, document.id()))
                .isNull();
    }

    @Test
    void aRejectedOperationCreatesNoAuditRecord() {
        assertThatThrownBy(() -> approve.approve(STANDARD, REQUEST_A)).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> changeRole.change(ADMIN, ADMIN, "STANDARD")).isInstanceOf(RuntimeException.class);

        assertThat(auditCount()).isZero();
    }

    // ---- inmutabilidad y ausencia de cascada ----

    @Test
    void thePersistedHistoryCannotBeUpdatedOrDeletedByAnySqlStatement() {
        approve.approve(ADMIN, REQUEST_A);

        assertThatThrownBy(() -> jdbc.update("UPDATE audit_logs SET actor_user_id = ?", STANDARD))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_logs"))
                .isInstanceOf(DataAccessException.class).hasMessageContaining("append-only");
        assertThat(auditCount()).isEqualTo(1);
    }

    @Test
    void deletingTheRelatedEntitiesDoesNotCascadeIntoTheHistory() {
        // Arrange
        approve.approve(ADMIN, REQUEST_A);
        Document document = upload.upload(STANDARD, new UploadDocument.Upload("a.pdf", "application/pdf", 3,
                new ByteArrayInputStream(new byte[]{1, 2, 3})));
        long before = auditCount();

        // Act
        jdbc.update("DELETE FROM user_permissions");
        jdbc.update("DELETE FROM permission_requests");
        jdbc.update("DELETE FROM documents WHERE id = ?", document.id());
        jdbc.update("DELETE FROM users WHERE id = ?", STANDARD);

        // Assert
        assertThat(before).isEqualTo(2);
        assertThat(auditCount()).isEqualTo(before);
    }

    // ---- consulta HTTP ----

    private String login(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn();
        Matcher matcher = ACCESS_TOKEN.matcher(result.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    @Test
    void theAdminQueryHonoursRolesAndEveryFilterAgainstPostgreSql() throws Exception {
        // Arrange: tres eventos del ADMIN en instantes conocidos (reloj controlable)
        Instant day = clock.instant();
        approve.approve(ADMIN, REQUEST_A);
        changeRole.change(ADMIN, TARGET, "ADMIN");
        upload.upload(STANDARD, new UploadDocument.Upload("a.pdf", "application/pdf", 3,
                new ByteArrayInputStream(new byte[]{1, 2, 3})));
        String admin = login("audit-it-admin@example.test");
        String standard = login("audit-it-standard@example.test");
        String today = java.time.LocalDate.ofInstant(day, java.time.ZoneOffset.UTC).toString();
        String tomorrow = java.time.LocalDate.ofInstant(day, java.time.ZoneOffset.UTC).plusDays(1).toString();

        // Roles
        mvc.perform(get("/api/v1/admin/audit-logs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/audit-logs").header("Authorization", "Bearer " + standard))
                .andExpect(status().isForbidden());

        // Sin filtros, por usuario, por tipo y combinados
        mvc.perform(get("/api/v1/admin/audit-logs").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get("/api/v1/admin/audit-logs").param("userId", ADMIN.toString())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/admin/audit-logs").param("entityType", "DOCUMENT")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].action").value("DOCUMENT_UPLOADED"))
                .andExpect(jsonPath("$.items[0].previousValue.exists").value(false))
                .andExpect(jsonPath("$.items[0].newValue.mediaType").value("application/pdf"));
        mvc.perform(get("/api/v1/admin/audit-logs").param("userId", ADMIN.toString()).param("entityType", "USER")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].action").value("USER_ROLE_CHANGED"));

        // Un día completo: desde inclusivo, hasta exclusivo (el día siguiente)
        mvc.perform(get("/api/v1/admin/audit-logs").param("desde", today).param("hasta", tomorrow)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get("/api/v1/admin/audit-logs").param("desde", tomorrow)
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        // hasta == instante exacto del evento más antiguo: excluido
        Instant oldest = jdbc.queryForObject("SELECT min(occurred_at) FROM audit_logs", java.time.OffsetDateTime.class)
                .toInstant();
        mvc.perform(get("/api/v1/admin/audit-logs").param("hasta", oldest.toString())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/audit-logs").param("desde", oldest.toString())
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));

        // Paginación e inválidos
        mvc.perform(get("/api/v1/admin/audit-logs").param("size", "2").param("page", "1")
                        .header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/v1/admin/audit-logs").param("entityType", "NOPE")
                        .header("Authorization", "Bearer " + admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/audit-logs").param("userId", "nope")
                        .header("Authorization", "Bearer " + admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/audit-logs").param("desde", "2026-02-30")
                        .header("Authorization", "Bearer " + admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/admin/audit-logs").param("size", "101")
                        .header("Authorization", "Bearer " + admin)).andExpect(status().isBadRequest());
    }

    @Test
    void aDemotedAdminWithAStillValidTokenIsRejectedByTheUseCaseItself() {
        // Invocación directa (sin HTTP): la autorización se revalida en la base, no en el token
        assertThatThrownBy(() -> listAuditLogs.list(STANDARD, null, null, null, null, 0, 20))
                .isInstanceOf(com.stockflow.audit.application.AuditAccessDeniedException.class);
        assertThatThrownBy(() -> listAuditLogs.list(null, null, null, null, null, 0, 20))
                .isInstanceOf(com.stockflow.audit.application.AuditAccessDeniedException.class);
        assertThat(listAuditLogs.list(ADMIN, null, null, null, null, 0, 20).totalElements()).isZero();
    }
}

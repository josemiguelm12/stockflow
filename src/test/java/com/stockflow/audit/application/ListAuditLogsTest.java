package com.stockflow.audit.application;

import com.stockflow.audit.domain.AuditAction;
import com.stockflow.audit.domain.AuditEntityType;
import com.stockflow.audit.domain.AuditEntry;
import com.stockflow.support.InMemoryAuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

class ListAuditLogsTest {

    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000a4101");
    private static final UUID STANDARD = UUID.fromString("00000000-0000-0000-0000-0000000a4102");
    private static final UUID USER_A = UUID.fromString("00000000-0000-0000-0000-0000000a4103");
    private static final UUID USER_B = UUID.fromString("00000000-0000-0000-0000-0000000a4104");

    private final InMemoryAuditLogRepository repository = new InMemoryAuditLogRepository();
    private final AuditAccessGuard guard = userId -> ADMIN.equals(userId);
    private final ListAuditLogs list = new ListAuditLogs(repository, guard);

    // ---- RF-AUD-07: autorización en el caso de uso ----

    @Test
    void aStandardUserInvokingTheUseCaseDirectlyIsRejectedAndSeesNothing() {
        // Arrange
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");

        // Act
        Throwable thrown = catchThrowable(() -> list.list(STANDARD, null, null, null, null, 0, 20));

        // Assert
        assertThat(thrown).isInstanceOf(AuditAccessDeniedException.class);
    }

    @Test
    void aCallWithoutAnAuthenticatedActorIsRejected() {
        assertThatThrownBy(() -> list.list(null, null, null, null, null, 0, 20))
                .isInstanceOf(AuditAccessDeniedException.class);
    }

    @Test
    void anAdminListsTheNewestEntriesFirst() {
        // Arrange
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");
        add(USER_A, AuditEntityType.DOCUMENT, "2026-03-07T10:00:00Z");

        // Act
        ListAuditLogs.Page page = list.list(ADMIN, null, null, null, null, 0, 20);

        // Assert
        assertThat(page.totalElements()).isEqualTo(2);
        assertThat(page.items()).extracting(AuditEntry::occurredAt)
                .containsExactly(Instant.parse("2026-03-07T10:00:00Z"), Instant.parse("2026-03-05T10:00:00Z"));
    }

    // ---- filtros individuales y combinados ----

    @Test
    void filteringByActorReturnsOnlyThatActorsEntries() {
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");
        add(USER_B, AuditEntityType.USER, "2026-03-05T11:00:00Z");

        ListAuditLogs.Page page = list.list(ADMIN, USER_B.toString(), null, null, null, 0, 20);

        assertThat(page.items()).extracting(AuditEntry::actorUserId).containsExactly(USER_B);
    }

    @Test
    void filteringByEntityTypeReturnsOnlyThatType() {
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");
        add(USER_A, AuditEntityType.DOCUMENT, "2026-03-05T11:00:00Z");

        ListAuditLogs.Page page = list.list(ADMIN, null, "DOCUMENT", null, null, 0, 20);

        assertThat(page.items()).extracting(AuditEntry::entityType).containsExactly(AuditEntityType.DOCUMENT);
    }

    @Test
    void filtersCombineWithAnd() {
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");
        add(USER_A, AuditEntityType.DOCUMENT, "2026-03-05T11:00:00Z");
        add(USER_B, AuditEntityType.DOCUMENT, "2026-03-05T12:00:00Z");
        add(USER_A, AuditEntityType.DOCUMENT, "2026-04-05T12:00:00Z");

        ListAuditLogs.Page page = list.list(ADMIN, USER_A.toString(), "DOCUMENT", "2026-03-01", "2026-04-01", 0, 20);

        assertThat(page.items()).extracting(AuditEntry::occurredAt)
                .containsExactly(Instant.parse("2026-03-05T11:00:00Z"));
    }

    // ---- límites temporales: desde inclusivo, hasta exclusivo, UTC ----

    @Test
    void desdeIsInclusiveAndHastaIsExclusive() {
        add(USER_A, AuditEntityType.USER, "2026-03-04T23:59:59Z");
        add(USER_A, AuditEntityType.USER, "2026-03-05T00:00:00Z");
        add(USER_A, AuditEntityType.USER, "2026-03-05T23:59:59Z");
        add(USER_A, AuditEntityType.USER, "2026-03-06T00:00:00Z");

        ListAuditLogs.Page page = list.list(ADMIN, null, null, "2026-03-05", "2026-03-06", 0, 20);

        assertThat(page.items()).extracting(AuditEntry::occurredAt).containsExactly(
                Instant.parse("2026-03-05T23:59:59Z"), Instant.parse("2026-03-05T00:00:00Z"));
    }

    @Test
    void anInstantWithAnOffsetIsNormalisedToUtc() {
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");

        // 12:00+02:00 == 10:00Z: inclusive on desde
        ListAuditLogs.Page page = list.list(ADMIN, null, null, "2026-03-05T12:00:00+02:00", null, 0, 20);

        assertThat(page.totalElements()).isEqualTo(1);
    }

    @Test
    void anEmptyIntervalWithEqualBoundsReturnsNothing() {
        add(USER_A, AuditEntityType.USER, "2026-03-05T10:00:00Z");

        ListAuditLogs.Page page = list.list(ADMIN, null, null, "2026-03-05", "2026-03-05", 0, 20);

        assertThat(page.items()).isEmpty();
    }

    // ---- filtros inválidos ----

    @ParameterizedTest
    @ValueSource(strings = {"not-a-uuid", "123", "00000000-0000-0000-0000-00000000000g"})
    void anInvalidUserIdIsRejected(String userId) {
        assertThat(invalidField(() -> list.list(ADMIN, userId, null, null, null, 0, 20))).isEqualTo("userId");
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVENTORY", "user", "PERMISSION", "USER;DROP"})
    void anUnknownEntityTypeIsRejected(String type) {
        assertThat(invalidField(() -> list.list(ADMIN, null, type, null, null, 0, 20))).isEqualTo("entityType");
    }

    @ParameterizedTest
    @ValueSource(strings = {"yesterday", "2026-13-01", "2026-03-5", "2026-03-05T10:00:00"})
    void anInvalidDateIsRejected(String value) {
        assertThat(invalidField(() -> list.list(ADMIN, null, null, value, null, 0, 20))).isEqualTo("desde");
        assertThat(invalidField(() -> list.list(ADMIN, null, null, null, value, 0, 20))).isEqualTo("hasta");
    }

    @Test
    void desdeAfterHastaIsRejected() {
        assertThat(invalidField(() -> list.list(ADMIN, null, null, "2026-03-06", "2026-03-05", 0, 20)))
                .isEqualTo("desde");
    }

    @Test
    void invalidPaginationIsRejected() {
        assertThat(invalidField(() -> list.list(ADMIN, null, null, null, null, -1, 20))).isEqualTo("page");
        assertThat(invalidField(() -> list.list(ADMIN, null, null, null, null, 0, 0))).isEqualTo("size");
        assertThat(invalidField(() -> list.list(ADMIN, null, null, null, null, 0, 101))).isEqualTo("size");
    }

    @Test
    void paginationSplitsTheResultAndReportsTotals() {
        for (int i = 0; i < 5; i++) {
            add(USER_A, AuditEntityType.USER, "2026-03-0" + (i + 1) + "T10:00:00Z");
        }

        ListAuditLogs.Page second = list.list(ADMIN, null, null, null, null, 1, 2);

        assertThat(second.items()).hasSize(2);
        assertThat(second.totalElements()).isEqualTo(5);
        assertThat(second.totalPages()).isEqualTo(3);
    }

    // ---- RF-AUD-06: sin operaciones de edición ni de borrado ----

    @Test
    void theAuditRepositoryOffersOnlyInsertAndQuery() {
        Set<String> methods = Arrays.stream(AuditLogRepository.class.getDeclaredMethods())
                .map(Method::getName).collect(java.util.stream.Collectors.toSet());

        assertThat(methods).containsExactlyInAnyOrder("insert", "find", "count");
    }

    @Test
    void noAuditApplicationTypeExposesAMutatingOperation() {
        for (Class<?> type : new Class<?>[]{AuditLogRepository.class, AuditTrail.class, ListAuditLogs.class,
                AuditRecorder.class}) {
            assertThat(Arrays.stream(type.getDeclaredMethods()).map(m -> m.getName().toLowerCase()))
                    .as(type.getSimpleName())
                    .noneMatch(n -> n.startsWith("update") || n.startsWith("delete") || n.startsWith("remove")
                            || n.startsWith("save") || n.startsWith("edit") || n.startsWith("purge"));
        }
    }

    private void add(UUID actor, AuditEntityType type, String at) {
        AuditAction action = type == AuditEntityType.DOCUMENT ? AuditAction.DOCUMENT_DELETED
                : AuditAction.USER_ROLE_CHANGED;
        Map<String, Object> value = type == AuditEntityType.DOCUMENT ? Map.of("exists", true) : Map.of("role", "ADMIN");
        repository.insert(new AuditEntry(UUID.randomUUID(), actor, action, type, UUID.randomUUID(),
                Instant.parse(at), value, value));
    }

    private static String invalidField(Runnable call) {
        Throwable thrown = catchThrowable(call::run);
        assertThat(thrown).isInstanceOf(InvalidAuditQueryException.class);
        return ((InvalidAuditQueryException) thrown).field();
    }
}

package com.stockflow.inventory;

import com.stockflow.support.AbstractPostgresIT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Consultas de órdenes e historial de solicitudes con login real, SecurityConfig y PostgreSQL. */
class PurchaseOrderQueryHttpIT extends AbstractPostgresIT {

    private static final String PASSWORD = "Passw0rd-secret";
    private static final String ORDERS = "/api/v1/purchase-orders";
    private static final String REQUESTS = "/api/v1/permission-requests";
    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\":\"([^\"]+)\"");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID ownerId;
    private UUID otherId;
    private String admin;
    private String owner;
    private String other;
    private UUID own;
    private UUID foreign;
    private UUID historical;

    @BeforeEach
    void prepare() throws Exception {
        createUser("query-admin@example.test", "ADMIN");
        ownerId = createUser("query-owner@example.test", "STANDARD");
        otherId = createUser("query-other@example.test", "STANDARD");
        admin = token("query-admin@example.test");
        owner = token("query-owner@example.test");
        other = token("query-other@example.test");
        own = order(ownerId, "DRAFT", "2026-01-03T00:00:00Z");
        foreign = order(otherId, "SUBMITTED", "2026-01-02T00:00:00Z");
        historical = order(null, "DRAFT", "2026-01-01T00:00:00Z");
    }

    @Test
    void anAdminSeesEveryOrderNewestFirstWithPagingAndStateFilter() throws Exception {
        String first = body(ORDERS + "?size=2", admin, 200);
        assertThat(first).contains("\"totalElements\":3", "\"totalPages\":2", own.toString(), foreign.toString())
                .doesNotContain(historical.toString());
        assertThat(first.indexOf(own.toString())).isLessThan(first.indexOf(foreign.toString()));
        assertThat(body(ORDERS + "?size=2&page=1", admin, 200)).contains(historical.toString());
        assertThat(body(ORDERS + "?status=SUBMITTED", admin, 200)).contains(foreign.toString())
                .doesNotContain(own.toString());
    }

    @Test
    void aStandardOnlySeesItsOwnOrdersAndCannotWidenTheScope() throws Exception {
        assertThat(body(ORDERS + "?ownerId=" + otherId, owner, 200)).contains(own.toString(), "\"totalElements\":1")
                .doesNotContain(foreign.toString(), historical.toString());
        assertThat(body(ORDERS + "/" + own, owner, 200)).contains("\"status\":\"DRAFT\"");
        body(ORDERS + "/" + foreign, owner, 403);
        body(ORDERS + "/" + historical, owner, 403);
        body(ORDERS + "/" + own, other, 403);
        body(ORDERS + "/" + historical, admin, 200);
    }

    @Test
    void invalidAndAnonymousQueriesAreControlled() throws Exception {
        body(ORDERS + "?status=nope", admin, 400);
        body(ORDERS + "?size=101", admin, 400);
        body(ORDERS + "?page=-1", admin, 400);
        body(ORDERS + "/not-a-uuid", admin, 400);
        body(ORDERS + "/" + UUID.randomUUID(), admin, 404);
        assertThat(mvc.perform(get(ORDERS)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mvc.perform(get(REQUESTS)).andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    void permissionHistoryRespectsOwnershipAndKeepsResolvedRequests() throws Exception {
        UUID mine = request(owner);
        UUID theirs = request(other);
        assertThat(mvc.perform(post(REQUESTS + "/" + mine + "/approve").header("Authorization", "Bearer " + admin))
                .andReturn().getResponse().getStatus()).isEqualTo(204);

        assertThat(body(REQUESTS, owner, 200)).contains(mine.toString(), "\"status\":\"APPLIED\"")
                .doesNotContain(theirs.toString());
        assertThat(body(REQUESTS, admin, 200)).contains(mine.toString(), theirs.toString());
        assertThat(body(REQUESTS + "?mine=true", admin, 200)).contains("\"totalElements\":0");
        assertThat(body(REQUESTS + "?status=PENDING", admin, 200)).contains(theirs.toString())
                .doesNotContain(mine.toString());
        body(REQUESTS + "?status=x", admin, 400);
        body(REQUESTS + "?size=0", admin, 400);
    }

    private String body(String url, String token, int expected) throws Exception {
        MvcResult result = mvc.perform(get(url).header("Authorization", "Bearer " + token)).andReturn();
        assertThat(result.getResponse().getStatus()).isEqualTo(expected);
        return result.getResponse().getContentAsString();
    }

    private UUID request(String token) throws Exception {
        String response = mvc.perform(post(REQUESTS).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"permissionCode\":\"PURCHASE_ORDER_CREATE\"}"))
                .andReturn().getResponse().getContentAsString();
        Matcher id = Pattern.compile("\"id\":\"([^\"]+)\"").matcher(response);
        assertThat(id.find()).isTrue();
        return UUID.fromString(id.group(1));
    }

    private UUID order(UUID ownerUser, String state, String createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO purchase_orders (id, supplier_id, owner_user_id, state, created_at) "
                + "VALUES (?, ?, ?, ?, ?)", id, UUID.randomUUID(), ownerUser, state, OffsetDateTime.parse(createdAt));
        return id;
    }

    private UUID createUser(String email, String role) {
        UUID id = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.of(2025, 12, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        jdbc.update("INSERT INTO users (id, email_normalized, password_hash, role, account_status, "
                        + "activation_completed_at, created_at, updated_at) VALUES (?, ?, ?, ?, 'ACTIVE', ?, ?, ?)",
                id, email, new BCryptPasswordEncoder().encode(PASSWORD), role, now, now, now);
        return id;
    }

    private String token(String email) throws Exception {
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andReturn().getResponse().getContentAsString();
        Matcher token = ACCESS_TOKEN.matcher(response);
        assertThat(token.find()).isTrue();
        return token.group(1);
    }
}

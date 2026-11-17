package com.autofolio.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.autofolio.AbstractPostgresIT;
import com.autofolio.auth.PasswordResetMailer;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.JsonNodeFeature;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "app.lock.timeout=500ms")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Tag("integration")
@DisplayName("Testes de Integração - veículo: lock timeout, serialização e índices (V9)")
class VehicleHardeningIT extends AbstractPostgresIT {

    private static final String BASE = "/api/v1/vehicles/";
    private static final String PASSWORD = "SenhaForte1";
    private static final String EMAIL = "a@teste.com";
    private static final String SLUG = "vendedor-a";
    private static TimeZone originalZone;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @MockBean
    private PasswordResetMailer mailer;

    @BeforeAll
    static void useNonUtcZone() {
        // O offset de uma entidade recém-gravada vem do fuso da JVM; fora de UTC o defeito do
        // backlog #29 (-04:00 no POST/PUT, Z no GET) aparece em qualquer máquina
        originalZone = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("America/Manaus"));
    }

    @AfterAll
    static void restoreZone() {
        TimeZone.setDefault(originalZone);
    }

    @BeforeEach
    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM cash_flow_entries");
        jdbc.update("DELETE FROM vehicles");
        jdbc.update("DELETE FROM password_reset_tokens");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM user_profiles");
        jdbc.update("DELETE FROM users");
    }

    private JsonNode json(MvcResult result) throws Exception {
        // BigDecimal exato preserva a escala do corpo (double e o padrão do Jackson a perdem)
        return objectMapper.reader().with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .without(JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
                .readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String registerToken() throws Exception {
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("name", "Vendedor", "email", EMAIL,
                        "slug", SLUG, "password", PASSWORD)))).andReturn();
        return json(result).get("accessToken").asText();
    }

    private MvcResult call(MockHttpServletRequestBuilder request, String token, Object body)
            throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(request).andReturn();
    }

    private static Map<String, Object> body(int price) {
        var body = new HashMap<String, Object>();
        body.put("brand", "Volkswagen");
        body.put("model", "Golf GTI");
        body.put("yearFab", 2020);
        body.put("yearMod", 2021);
        body.put("km", 45_000);
        body.put("color", "Preto");
        body.put("engine", "2.0 TSI");
        body.put("transmission", "AUTOMATIC");
        body.put("fuel", "FLEX");
        body.put("condition", "EXCELLENT");
        body.put("askingPrice", price);
        return body;
    }

    @Test
    @DisplayName("Dado um veículo travado por outra transação, quando o PUT espera mais que o "
            + "lock timeout, então responde 409 em ProblemDetail e libera depois")
    void givenLockedVehicle_whenPut_thenConflictAfterLockTimeout() throws Exception {
        var token = registerToken();
        var id = json(call(post("/api/v1/vehicles"), token, body(50_000))).get("id").asText();
        var locked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            final var holder = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .execute(status -> {
                        jdbc.queryForList("SELECT id FROM vehicles WHERE id = ?::uuid FOR UPDATE",
                                id);
                        locked.countDown();
                        await(release);
                        return null;
                    }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

            var started = System.nanoTime();
            var blocked = executor.submit(() -> call(put(BASE + id), token, body(60_000)));
            var response = blocked.get(10, TimeUnit.SECONDS);
            var waitedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            assertThat(waitedMs).isGreaterThanOrEqualTo(400);
            assertThat(response.getResponse().getStatus()).isEqualTo(409);
            var problem = json(response);
            assertThat(problem.get("detail").asText())
                    .isEqualTo("O recurso está sendo alterado por outra operação. "
                            + "Tente novamente.");
            assertThat(problem.get("type").asText())
                    .isEqualTo("https://autofolio.com/errors/conflict");
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
        }
        assertThat(jdbc.queryForObject("SELECT price FROM vehicles", BigDecimal.class))
                .isEqualByComparingTo("50000");

        // O lock_timeout é local à transação: sem lock, o mesmo PUT passa
        assertThat(call(put(BASE + id), token, body(60_000)).getResponse().getStatus())
                .isEqualTo(200);
    }

    @Test
    @DisplayName("Dado o mesmo veículo, quando POST, PUT, PATCH, GET e listagem o devolvem, "
            + "então preço tem 2 casas e as datas estão em UTC, iguais entre os corpos")
    void givenSameVehicle_whenReadAcrossEndpoints_thenPriceAndDatesAreUniform() throws Exception {
        var token = registerToken();

        var posted = json(call(post("/api/v1/vehicles"), token, body(95_000)));
        var id = posted.get("id").asText();
        var detail = json(call(get(BASE + id), token, null));
        var listed = json(call(get("/api/v1/vehicles"), token, null)).get("content").get(0);
        var putted = json(call(put(BASE + id), token, body(95_000)));
        var patched = json(call(patch(BASE + id + "/status"), token,
                Map.of("status", "FOR_SALE")));
        var detailAfter = json(call(get(BASE + id), token, null));

        for (var response : List.of(posted, detail, listed, putted, patched, detailAfter)) {
            // toPlainString mantém a escala que chegou no corpo (isEqualByComparingTo a ignoraria)
            assertThat(response.get("askingPrice").decimalValue().toPlainString())
                    .isEqualTo("95000.00");
            assertThat(response.get("createdAt").asText()).endsWith("Z");
        }
        // Sem despesa o total vem do COALESCE do service: também com 2 casas
        assertThat(detail.get("totalCost").decimalValue().toPlainString()).isEqualTo("0.00");
        for (var response : List.of(posted, detail, putted, patched, detailAfter)) {
            assertThat(response.get("updatedAt").asText()).endsWith("Z");
        }
        // Precisão: o Postgres guarda microssegundos e a entidade em memória tem mais
        assertThat(instant(posted, "createdAt")).isEqualTo(instant(detail, "createdAt"))
                .isEqualTo(instant(listed, "createdAt")).isEqualTo(instant(putted, "createdAt"))
                .isEqualTo(instant(patched, "createdAt"));
        assertThat(instant(posted, "updatedAt")).isEqualTo(instant(detail, "updatedAt"));
    }

    private static OffsetDateTime instant(JsonNode node, String field) {
        return OffsetDateTime.parse(node.get(field).asText()).truncatedTo(ChronoUnit.MILLIS);
    }

    @Test
    @DisplayName("Dado o schema após a V9, quando consulta os índices, então os redundantes "
            + "sumiram e os necessários continuam")
    void givenV9_whenListIndexes_thenRedundantOnesAreGone() {
        var names = jdbc.queryForList("SELECT indexname FROM pg_indexes "
                + "WHERE schemaname = current_schema()", String.class);

        assertThat(names).doesNotContain("idx_users_email", "idx_users_slug",
                "idx_vehicles_user_id");
        assertThat(names).contains("users_email_key", "users_slug_key",
                "idx_vehicles_user_status_created");
    }

    @Test
    @DisplayName("Dado 30 mil veículos, quando EXPLAIN da listagem (com e sem status), então "
            + "usa o índice da V7 e não faz Seq Scan")
    void givenManyVehicles_whenExplainListing_thenUsesV7Index() throws Exception {
        registerToken();
        var userId = jdbc.queryForObject("SELECT id::text FROM users", String.class);
        var other = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, name, email, slug, password_hash) "
                + "VALUES (?::uuid, 'O', 'o@teste.com', 'o', 'x')", other.toString());
        // 30 mil veículos: 3 mil do usuário (3 status) e o resto de outro dono
        jdbc.update("INSERT INTO vehicles (user_id, brand, model, year_fab, year_mod, km, price, "
                + "status, condition, color, engine, transmission, fuel, created_at) "
                + "SELECT CASE WHEN g % 10 = 0 THEN ?::uuid ELSE ?::uuid END, 'Marca', 'Modelo', "
                + "2020, 2020, 1000, 50000, "
                + "(ARRAY['DRAFT','FOR_SALE','RESERVED'])[g % 3 + 1]::vehicle_status, "
                + "'GOOD', 'Preto', '1.0', 'MANUAL', 'FLEX', now() - g * interval '1 minute' "
                + "FROM generate_series(1, 30000) g", userId, other.toString());
        jdbc.execute("ANALYZE vehicles");

        var withoutStatus = plan("SELECT * FROM vehicles WHERE user_id = '" + userId
                + "' AND deleted_at IS NULL ORDER BY created_at DESC, id LIMIT 20");
        var withStatus = plan("SELECT * FROM vehicles WHERE user_id = '" + userId
                + "' AND deleted_at IS NULL AND status = 'FOR_SALE' "
                + "ORDER BY created_at DESC, id LIMIT 20");

        assertThat(withoutStatus).as(withoutStatus).doesNotContain("Seq Scan")
                .contains("idx_vehicles_user_status_created");
        assertThat(withStatus).as(withStatus).doesNotContain("Seq Scan")
                .contains("idx_vehicles_user_status_created");
    }

    private String plan(String sql) {
        return String.join("\n", jdbc.queryForList("EXPLAIN (ANALYZE, COSTS OFF) " + sql,
                String.class));
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(15, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Latch não liberado em 15 s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

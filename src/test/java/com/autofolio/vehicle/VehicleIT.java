package com.autofolio.vehicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.autofolio.AbstractPostgresIT;
import com.autofolio.auth.PasswordResetMailer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Tag("integration")
@DisplayName("Testes de Integração - /vehicles (Postgres via Testcontainers)")
class VehicleIT extends AbstractPostgresIT {

    private static final String PASSWORD = "SenhaForte1";
    private static final String[] FUELS = {"GASOLINE", "ETHANOL", "FLEX", "DIESEL", "ELECTRIC",
        "HYBRID", "CNG"};

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private PasswordResetMailer mailer;

    @BeforeEach
    @AfterEach
    void cleanUp() {
        // vehicles tem FK RESTRICT para users: limpa antes dos usuários, e ao fim para não
        // quebrar os outros ITs que apagam users no mesmo Postgres
        jdbc.update("DELETE FROM cash_flow_entries");
        jdbc.update("DELETE FROM vehicles");
        jdbc.update("DELETE FROM password_reset_tokens");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM user_profiles");
        jdbc.update("DELETE FROM users");
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse()
                .getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode register(String email, String slug) throws Exception {
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("name", "Vendedor", "email", email,
                        "slug", slug, "password", PASSWORD)))).andReturn();
        return json(result);
    }

    private MvcResult create(String token, Map<String, Object> body) throws Exception {
        var request = post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request).andReturn();
    }

    private static Map<String, Object> validBody() {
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
        body.put("askingPrice", 89900.50);
        return body;
    }

    private long vehicleCount() {
        return Objects.requireNonNull(
                jdbc.queryForObject("SELECT count(*) FROM vehicles", Long.class));
    }

    @Test
    @DisplayName("201: grava DRAFT do usuário do JWT, ignora status/userId do corpo e devolve "
            + "o veículo completo")
    void shouldCreateDraftOwnedByCaller() throws Exception {
        var auth = register("a@teste.com", "vendedor-a");
        var other = register("b@teste.com", "vendedor-b");
        var body = validBody();
        body.put("status", "SOLD");
        body.put("userId", other.get("user").get("id").asText());
        body.put("description", "Revisado");

        var result = create(auth.get("accessToken").asText(), body);

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        var response = json(result);
        assertThat(result.getResponse().getHeader("Location"))
                .endsWith("/api/v1/vehicles/" + response.get("id").asText());
        assertThat(response.get("id").asText()).isNotBlank();
        assertThat(response.get("status").asText()).isEqualTo("DRAFT");
        assertThat(response.get("askingPrice").decimalValue()).isEqualByComparingTo("89900.50");
        assertThat(response.get("transmission").asText()).isEqualTo("AUTOMATIC");
        assertThat(response.get("fuel").asText()).isEqualTo("FLEX");
        assertThat(response.get("condition").asText()).isEqualTo("EXCELLENT");
        assertThat(response.get("createdAt").asText()).isNotBlank();
        assertThat(response.get("updatedAt").asText()).isNotBlank();
        assertThat(response.has("userId")).isFalse();

        var row = jdbc.queryForMap("SELECT * FROM vehicles");
        assertThat(row.get("id").toString()).isEqualTo(response.get("id").asText());
        assertThat(row.get("user_id").toString())
                .isEqualTo(auth.get("user").get("id").asText());
        assertThat(row.get("status")).hasToString("DRAFT");
        assertThat(row.get("price")).hasToString("89900.50");
        assertThat(row.get("year_mod")).isEqualTo(2021);
        assertThat(row.get("color")).isEqualTo("Preto");
        assertThat(row.get("engine")).isEqualTo("2.0 TSI");
        assertThat(row.get("description")).isEqualTo("Revisado");
        assertThat(vehicleCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Todos os valores dos enums novos são aceitos pelo banco")
    void shouldAcceptEveryEnumValue() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        for (var transmission : new String[] {"MANUAL", "AUTOMATIC", "CVT"}) {
            for (var fuel : FUELS) {
                var body = validBody();
                body.put("transmission", transmission);
                body.put("fuel", fuel);
                assertThat(create(token, body).getResponse().getStatus()).isEqualTo(201);
            }
        }
        assertThat(vehicleCount()).isEqualTo(21);
    }

    @Test
    @DisplayName("Sem token ou com token inválido: 401; conta desativada: 401 e nada é gravado")
    void shouldRequireActiveAuthentication() throws Exception {
        assertThat(create(null, validBody()).getResponse().getStatus()).isEqualTo(401);
        assertThat(create("lixo", validBody()).getResponse().getStatus()).isEqualTo(401);

        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        jdbc.update("UPDATE users SET active = false");
        var rejected = create(token, validBody());

        assertThat(rejected.getResponse().getStatus()).isEqualTo(401);
        assertThat(json(rejected).get("detail").asText())
                .isEqualTo("Autenticação necessária ou token inválido.");
        assertThat(vehicleCount()).isZero();
    }

    @Test
    @DisplayName("400 de validação: anos, preço, campos ausentes; contrato de erro e nada gravado")
    void shouldRejectInvalidData() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();

        var nextYear = Year.now().getValue() + 1;
        var cases = new Object[][] {
            {"yearFab", 1899, "yearFab"},
            {"yearFab", nextYear, "yearFab"},
            {"yearMod", 2022, "yearMod"},
            {"askingPrice", 0, "askingPrice"},
            {"askingPrice", -10, "askingPrice"},
            {"km", -1, "km"},
            {"brand", "", "brand"},
        };
        for (var c : cases) {
            var body = validBody();
            body.put((String) c[0], c[1]);

            var result = create(token, body);

            assertThat(result.getResponse().getStatus()).as(c[0] + "=" + c[1]).isEqualTo(400);
            assertThat(result.getResponse().getContentType())
                    .startsWith("application/problem+json");
            var error = json(result);
            assertThat(error.get("errors").get(0).get("field").asText()).isEqualTo(c[2]);
            assertThat(error.get("errors").get(0).get("message").asText()).isNotBlank();
            assertThat(error.has("requestId")).isTrue();
        }

        var missing = create(token, new HashMap<>());
        assertThat(missing.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(missing).get("errors")).hasSize(11);
        assertThat(vehicleCount()).isZero();
    }

    @Test
    @DisplayName("yearFab no ano atual e yearMod no ano seguinte: aceitos")
    void shouldAcceptCurrentYear() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        var body = validBody();
        body.put("yearFab", Year.now().getValue());
        body.put("yearMod", Year.now().getValue() + 1);

        assertThat(create(token, body).getResponse().getStatus()).isEqualTo(201);
    }

    @Test
    @DisplayName("Banco recusa dados fora do domínio mesmo sem passar pela API (CHECK da V6)")
    void shouldEnforceCheckConstraints() throws Exception {
        register("a@teste.com", "vendedor-a");
        var userId = jdbc.queryForObject("SELECT id FROM users", UUID.class);
        var insert = "INSERT INTO vehicles (user_id, brand, model, year_fab, year_mod, km, "
                + "price, condition, color, engine, transmission, fuel) VALUES "
                + "(?, 'B', 'M', ?, ?, ?, ?, 'GOOD', 'c', 'e', 'MANUAL', 'FLEX')";

        assertThat(jdbc.update(insert, userId, 2020, 2020, 0, 1)).isEqualTo(1);
        for (var bad : new Object[][] {
            {1899, 1899, 0, 1}, {2020, 2022, 0, 1}, {2020, 2019, 0, 1},
            {2020, 2020, -1, 1}, {2020, 2020, 0, 0}}) {
            assertThatThrownBy(() -> jdbc.update(insert, userId, bad[0], bad[1], bad[2], bad[3]))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    // ---- GET /vehicles

    private MvcResult list(String token, String query) throws Exception {
        var request = get("/api/v1/vehicles" + query);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request).andReturn();
    }

    private void seed(String token, String brand, int km, double price) throws Exception {
        var body = validBody();
        body.put("brand", brand);
        body.put("km", km);
        body.put("askingPrice", price);
        assertThat(create(token, body).getResponse().getStatus()).isEqualTo(201);
    }

    private static List<String> brands(JsonNode page) {
        var values = new ArrayList<String>();
        page.get("content").forEach(n -> values.add(n.get("brand").asText()));
        return values;
    }

    @Test
    @DisplayName("GET: só os veículos do dono, sem soft deleted; padrão createdAt desc e paginação")
    void shouldListOnlyOwnActiveVehicles() throws Exception {
        var a = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        seed(a, "Ford", 10, 50_000);
        seed(a, "Fiat", 20, 30_000);
        seed(a, "Honda", 30, 70_000);
        var b = register("b@teste.com", "vendedor-b").get("accessToken").asText();
        seed(b, "Outro", 1, 1_000);
        jdbc.update("UPDATE vehicles SET deleted_at = now() WHERE brand = 'Honda'");

        var result = list(a, "");

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var page = json(result);
        assertThat(brands(page)).containsExactly("Fiat", "Ford");
        assertThat(page.get("page").asInt()).isZero();
        assertThat(page.get("size").asInt()).isEqualTo(12);
        assertThat(page.get("totalElements").asLong()).isEqualTo(2);
        assertThat(page.get("totalPages").asInt()).isEqualTo(1);
        assertThat(page.get("content").get(0).has("userId")).isFalse();
        assertThat(page.get("content").get(0).has("description")).isFalse();

        var second = json(list(a, "?size=1&page=1"));
        assertThat(brands(second)).containsExactly("Ford");
        assertThat(second.get("totalPages").asInt()).isEqualTo(2);
        assertThat(brands(json(list(a, "?page=5")))).isEmpty();
    }

    @Test
    @DisplayName("GET: filtros de status, brand (sem diferenciar maiúsculas) e faixa de preço")
    void shouldFilter() throws Exception {
        var a = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        seed(a, "Ford", 10, 50_000);
        seed(a, "Fiat", 20, 30_000);
        seed(a, "Honda", 30, 70_000);
        jdbc.update("UPDATE vehicles SET status = 'FOR_SALE' WHERE brand = 'Ford'");

        assertThat(brands(json(list(a, "?status=FOR_SALE")))).containsExactly("Ford");
        assertThat(brands(json(list(a, "?status=SOLD")))).isEmpty();
        assertThat(brands(json(list(a, "?brand=fIaT")))).containsExactly("Fiat");
        assertThat(brands(json(list(a, "?minPrice=50000&sort=km,asc"))))
                .containsExactly("Ford", "Honda");
        assertThat(brands(json(list(a, "?maxPrice=50000&sort=km,asc"))))
                .containsExactly("Ford", "Fiat");
        assertThat(brands(json(list(a, "?minPrice=40000&maxPrice=60000"))))
                .containsExactly("Ford");
    }

    @Test
    @DisplayName("GET: ordenação por askingPrice e km, asc e desc")
    void shouldSort() throws Exception {
        var a = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        seed(a, "Ford", 30, 50_000);
        seed(a, "Fiat", 10, 70_000);
        seed(a, "Honda", 20, 30_000);

        assertThat(brands(json(list(a, "?sort=askingPrice,asc"))))
                .containsExactly("Honda", "Ford", "Fiat");
        assertThat(brands(json(list(a, "?sort=askingPrice,desc"))))
                .containsExactly("Fiat", "Ford", "Honda");
        assertThat(brands(json(list(a, "?sort=km,asc"))))
                .containsExactly("Fiat", "Honda", "Ford");
        assertThat(brands(json(list(a, "?sort=createdAt,asc"))))
                .containsExactly("Ford", "Fiat", "Honda");
    }

    @Test
    @DisplayName("GET: sort fora da whitelist, size > 50, tipo errado e faixa invertida: 400")
    void shouldRejectInvalidListParams() throws Exception {
        var a = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        for (var query : new String[] {"?sort=price,asc", "?sort=user_id,asc", "?size=51",
                "?size=0", "?page=-1", "?page=50000000&size=50", "?status=XYZ", "?minPrice=abc",
                "?minPrice=10&maxPrice=1"}) {
            var result = list(a, query);
            assertThat(result.getResponse().getStatus()).as(query).isEqualTo(400);
            assertThat(result.getResponse().getContentType())
                    .startsWith("application/problem+json");
            var error = json(result);
            assertThat(error.get("errors").get(0).get("field").asText()).as(query).isNotBlank();
            assertThat(error.has("requestId")).isTrue();
        }
    }

    @Test
    @DisplayName("GET: sem token 401; conta desativada 401")
    void shouldRequireAuthenticationToList() throws Exception {
        assertThat(list(null, "").getResponse().getStatus()).isEqualTo(401);
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        jdbc.update("UPDATE users SET active = false");
        assertThat(list(token, "").getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("V7: status NOT NULL, deleted_at e o índice parcial da listagem")
    void shouldHaveV7Schema() {
        var nullable = jdbc.queryForObject("SELECT is_nullable FROM information_schema.columns "
                + "WHERE table_name = 'vehicles' AND column_name = 'status'", String.class);
        assertThat(nullable).isEqualTo("NO");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE "
                + "table_name = 'vehicles' AND column_name = 'deleted_at'", Long.class))
                .isEqualTo(1);
        var index = jdbc.queryForObject("SELECT indexdef FROM pg_indexes WHERE indexname = "
                + "'idx_vehicles_user_status_created'", String.class);
        assertThat(index).contains("user_id, status, created_at DESC")
                .contains("deleted_at IS NULL");
    }

    private static final String BASE = "/api/v1/vehicles/";

    private MvcResult call(MockHttpServletRequestBuilder request, String token, Object body)
            throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(request).andReturn();
    }

    private String createVehicle(String token) throws Exception {
        return json(create(token, validBody())).get("id").asText();
    }

    private int patchStatus(String token, String id, String status) throws Exception {
        return call(patch(BASE + id + "/status"), token, Map.of("status", status))
                .getResponse().getStatus();
    }

    private void insertEntry(String userId, String vehicleId, String type, String category,
            String amount, String date) {
        jdbc.update("INSERT INTO cash_flow_entries (user_id, vehicle_id, type, category, amount, "
                + "entry_date, description) VALUES (?::uuid, ?::uuid, ?::cashflow_type, "
                + "?::cashflow_category, ?::numeric, ?::date, 'desc')", userId, vehicleId, type,
                category, amount, date);
    }

    @Test
    @DisplayName("GET /{id}: specs, fotos por position, despesas EXPENSE e custo total no banco")
    void shouldGetDetail() throws Exception {
        var auth = register("a@teste.com", "vendedor-a");
        var token = auth.get("accessToken").asText();
        var userId = auth.get("user").get("id").asText();
        var id = createVehicle(token);
        jdbc.update("INSERT INTO vehicle_photos (vehicle_id, url, position) VALUES "
                + "(?::uuid, 'http://x/2.jpg', 2), (?::uuid, 'http://x/0.jpg', 0)", id, id);
        insertEntry(userId, id, "EXPENSE", "PART", "100.10", "2026-01-10");
        insertEntry(userId, id, "EXPENSE", "MECHANIC", "250.40", "2026-02-10");
        insertEntry(userId, id, "INCOME", "SALE", "9999.00", "2026-03-10");

        var result = call(get(BASE + id), token, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var detail = json(result);
        assertThat(detail.get("brand").asText()).isEqualTo("Volkswagen");
        assertThat(detail.get("photos").get(0).get("position").asInt()).isZero();
        assertThat(detail.get("photos").get(1).get("url").asText()).isEqualTo("http://x/2.jpg");
        assertThat(detail.get("expenses")).hasSize(2);
        assertThat(detail.get("expenses").get(0).get("category").asText()).isEqualTo("MECHANIC");
        assertThat(detail.get("totalCost").decimalValue()).isEqualByComparingTo("350.50");
        assertThat(detail.has("userId")).isFalse();
    }

    @Test
    @DisplayName("GET sem fotos nem despesas: listas vazias e custo 0")
    void shouldGetEmptyDetail() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        var detail = json(call(get(BASE + createVehicle(token)), token, null));

        assertThat(detail.get("photos")).isEmpty();
        assertThat(detail.get("expenses")).isEmpty();
        assertThat(detail.get("totalCost").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("Veículo de outro usuário, removido ou inexistente: 404 em todos os endpoints")
    void shouldHide404ForOtherOwnerDeletedOrMissing() throws Exception {
        var owner = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        var other = register("b@teste.com", "vendedor-b").get("accessToken").asText();
        var id = createVehicle(owner);
        var removed = createVehicle(owner);
        assertThat(call(delete(BASE + removed), owner, null).getResponse().getStatus())
                .isEqualTo(204);
        var ids = new String[] {id, removed, UUID.randomUUID().toString()};

        for (var target : ids) {
            var token = target.equals(id) ? other : owner;
            assertThat(call(get(BASE + target), token, null).getResponse().getStatus())
                    .isEqualTo(404);
            assertThat(call(put(BASE + target), token, validBody()).getResponse().getStatus())
                    .isEqualTo(404);
            assertThat(patchStatus(token, target, "FOR_SALE")).isEqualTo(404);
            assertThat(call(delete(BASE + target), token, null).getResponse().getStatus())
                    .isEqualTo(404);
        }
        var untouched = jdbc.queryForMap("SELECT status, deleted_at FROM vehicles WHERE id = "
                + "?::uuid", id);
        assertThat(untouched.get("status")).hasToString("DRAFT");
        assertThat(untouched.get("deleted_at")).isNull();
        assertThat(call(get(BASE + "abc"), owner, null).getResponse().getStatus())
                .isEqualTo(400);
        assertThat(call(get(BASE + id), null, null).getResponse().getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("PUT: atualiza os campos, mantém status e id, revalida anos (400)")
    void shouldUpdate() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        var id = createVehicle(token);
        assertThat(patchStatus(token, id, "FOR_SALE")).isEqualTo(200);
        var body = validBody();
        body.put("brand", "Fiat");
        body.put("km", 100);
        body.put("askingPrice", 50000);
        body.put("description", "Novo texto");

        var result = call(put(BASE + id), token, body);

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        var updated = json(result);
        assertThat(updated.get("id").asText()).isEqualTo(id);
        assertThat(updated.get("status").asText()).isEqualTo("FOR_SALE");
        assertThat(updated.get("brand").asText()).isEqualTo("Fiat");
        assertThat(updated.get("description").asText()).isEqualTo("Novo texto");
        var row = jdbc.queryForMap("SELECT brand, km, price FROM vehicles");
        assertThat(row.get("brand")).isEqualTo("Fiat");
        assertThat(row.get("km")).isEqualTo(100);
        assertThat(row.get("price")).hasToString("50000.00");

        jdbc.update("UPDATE vehicles SET status = 'SOLD'");
        assertThat(call(put(BASE + id), token, validBody()).getResponse().getStatus())
                .isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT brand FROM vehicles", String.class))
                .isEqualTo("Fiat");
        jdbc.update("UPDATE vehicles SET status = 'FOR_SALE'");

        body.put("yearMod", 2030);
        var invalid = call(put(BASE + id), token, body);
        assertThat(invalid.getResponse().getStatus()).isEqualTo(400);
        assertThat(json(invalid).get("errors").get(0).get("field").asText()).isEqualTo("yearMod");
    }

    @Test
    @DisplayName("PATCH status: transições válidas 200; inválidas e SOLD 409 sem alterar o banco")
    void shouldChangeStatus() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        var id = createVehicle(token);

        assertThat(patchStatus(token, id, "RESERVED")).isEqualTo(409);
        assertThat(patchStatus(token, id, "SOLD")).isEqualTo(409);
        assertThat(patchStatus(token, id, "FOR_SALE")).isEqualTo(200);
        assertThat(patchStatus(token, id, "FOR_SALE")).isEqualTo(409);
        assertThat(patchStatus(token, id, "DRAFT")).isEqualTo(409);
        assertThat(patchStatus(token, id, "RESERVED")).isEqualTo(200);
        assertThat(patchStatus(token, id, "SOLD")).isEqualTo(409);
        assertThat(patchStatus(token, id, "FOR_SALE")).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status::text FROM vehicles", String.class))
                .isEqualTo("FOR_SALE");
        jdbc.update("UPDATE vehicles SET status = 'SOLD'");
        assertThat(patchStatus(token, id, "FOR_SALE")).isEqualTo(409);
        assertThat(call(patch(BASE + id + "/status"), token, Map.of()).getResponse().getStatus())
                .isEqualTo(400);
    }

    @Test
    @DisplayName("DELETE: DRAFT vira soft delete (204, some do GET e da lista); outro status 409")
    void shouldSoftDelete() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        var draft = createVehicle(token);
        var onSale = createVehicle(token);
        assertThat(patchStatus(token, onSale, "FOR_SALE")).isEqualTo(200);

        assertThat(call(delete(BASE + onSale), token, null).getResponse().getStatus())
                .isEqualTo(409);
        assertThat(call(delete(BASE + draft), token, null).getResponse().getStatus())
                .isEqualTo(204);

        assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM vehicles WHERE id = "
                + "?::uuid", Boolean.class, draft)).isTrue();
        assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM vehicles WHERE id = "
                + "?::uuid", Boolean.class, onSale)).isTrue();
        assertThat(call(get(BASE + draft), token, null).getResponse().getStatus()).isEqualTo(404);
        assertThat(json(list(token, "")).get("totalElements").asInt()).isEqualTo(1);
        assertThat(call(delete(BASE + draft), token, null).getResponse().getStatus())
                .isEqualTo(404);
    }

    private List<Integer> concurrently(Callable<Integer> first, Callable<Integer> second)
            throws Exception {
        var latch = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var futures = Stream.of(first, second).map(task -> executor.submit(() -> {
                latch.await();
                return task.call();
            })).toList();
            latch.countDown();
            var results = new ArrayList<Integer>();
            for (var future : futures) {
                results.add(future.get());
            }
            return results;
        }
    }

    @Test
    @DisplayName("Corrida: dois PATCH iguais dão exatamente um 200 e um 409")
    void shouldSerializeConcurrentStatusChanges() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        for (var i = 0; i < 5; i++) {
            var id = createVehicle(token);
            var results = concurrently(() -> patchStatus(token, id, "FOR_SALE"),
                    () -> patchStatus(token, id, "FOR_SALE"));
            assertThat(results).containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    @DisplayName("Corrida DELETE x PATCH: resultado sempre consistente, sem ressuscitar nem vender")
    void shouldKeepConsistencyBetweenDeleteAndPatch() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        for (var i = 0; i < 5; i++) {
            var id = createVehicle(token);
            var results = concurrently(
                    () -> call(delete(BASE + id), token, null).getResponse().getStatus(),
                    () -> patchStatus(token, id, "FOR_SALE"));
            var row = jdbc.queryForMap("SELECT status::text AS status, deleted_at IS NOT NULL AS "
                    + "deleted FROM vehicles WHERE id = ?::uuid", id);
            if (results.get(0) == 204) {
                assertThat(results.get(1)).isEqualTo(404);
                assertThat(row.get("deleted")).isEqualTo(true);
                assertThat(row.get("status")).isEqualTo("DRAFT");
            } else {
                assertThat(results).containsExactly(409, 200);
                assertThat(row.get("deleted")).isEqualTo(false);
                assertThat(row.get("status")).isEqualTo("FOR_SALE");
            }
        }
    }

    @Test
    @DisplayName("Corrida DELETE x PUT: o PUT nunca desfaz o soft delete")
    void shouldNotResurrectDeletedVehicleOnPut() throws Exception {
        var token = register("a@teste.com", "vendedor-a").get("accessToken").asText();
        for (var i = 0; i < 5; i++) {
            var id = createVehicle(token);
            concurrently(
                    () -> call(delete(BASE + id), token, null).getResponse().getStatus(),
                    () -> call(put(BASE + id), token, validBody()).getResponse().getStatus());
            assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM vehicles WHERE id "
                    + "= ?::uuid", Boolean.class, id)).isTrue();
        }
    }
}

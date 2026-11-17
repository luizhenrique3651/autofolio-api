package com.autofolio.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.autofolio.AbstractPostgresIT;
import com.autofolio.shared.security.TokenHasher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Tag("integration")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Testes de Integração - segurança dos tokens (hash, JWT x senha, reset pendente, "
        + "limpeza, executor)")
class TokenSecurityIT extends AbstractPostgresIT {

    private static final String EMAIL = "vendedor@teste.com";
    private static final String OLD_PASSWORD = "SenhaAntiga1";
    private static final String NEW_PASSWORD = "SenhaNova123";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private PasswordResetService passwordResetService;
    @Autowired
    private ExpiredTokenCleaner cleaner;
    @Autowired
    @Qualifier("applicationTaskExecutor")
    private ThreadPoolTaskExecutor executor;

    @MockBean
    private PasswordResetMailer mailer;

    @BeforeEach
    void setUp() {
        reset(mailer);
        jdbc.update("DELETE FROM password_reset_tokens");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM user_profiles");
        jdbc.update("DELETE FROM users");
    }

    private JsonNode register() throws Exception {
        var result = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("name", "Vendedor Teste",
                        "email", EMAIL, "slug", "vendedor-teste", "password", OLD_PASSWORD))))
                .andReturn();
        return objectMapper.readTree(result.getResponse()
                .getContentAsString(StandardCharsets.UTF_8));
    }

    private int meStatus(String accessToken) throws Exception {
        return mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + accessToken)).andReturn().getResponse()
                .getStatus();
    }

    /** Dorme até o relógio virar o segundo: o iat do JWT tem precisão de segundos. */
    private static void nextSecond() throws InterruptedException {
        long ms = 1000 - (System.currentTimeMillis() % 1000);
        Thread.sleep(ms + 20);
    }

    @Test
    @DisplayName("given cadastro when persiste then o banco guarda só o hash do refresh token")
    void givenRegister_whenPersist_thenOnlyHashStored() throws Exception {
        var raw = register().get("refreshToken").asText();

        var stored = jdbc.queryForList("SELECT token_hash FROM refresh_tokens", String.class);

        assertThat(stored).containsExactly(TokenHasher.sha256Hex(raw));
        assertThat(stored).doesNotContain(raw);
        var refresh = mockMvc.perform(post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + raw + "\"}")).andReturn();
        assertThat(refresh.getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("given reset de senha when usa o JWT antigo then 401; o JWT do login novo passa")
    void givenPasswordReset_whenUsingOldJwt_thenUnauthorized() throws Exception {
        var oldAccess = register().get("accessToken").asText();
        assertThat(meStatus(oldAccess)).isEqualTo(200);
        nextSecond();
        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + EMAIL + "\"}"));
        var captor = ArgumentCaptor.forClass(String.class);
        Mockito.verify(mailer, Mockito.timeout(5000)).send(anyString(), anyString(),
                captor.capture(), any());

        var reset = mockMvc.perform(post("/api/v1/auth/reset-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("token", captor.getValue(),
                        "newPassword", NEW_PASSWORD)))).andReturn();

        assertThat(reset.getResponse().getStatus()).isEqualTo(200);
        assertThat(meStatus(oldAccess)).isEqualTo(401);
        var login = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", EMAIL,
                        "password", NEW_PASSWORD)))).andReturn();
        var newAccess = objectMapper.readTree(login.getResponse()
                .getContentAsString(StandardCharsets.UTF_8)).get("accessToken").asText();
        assertThat(meStatus(newAccess)).isEqualTo(200);
    }

    @Test
    @DisplayName("given troca de senha autenticada when usa o JWT antigo then 401")
    void givenPasswordChange_whenUsingOldJwt_thenUnauthorized() throws Exception {
        var oldAccess = register().get("accessToken").asText();
        nextSecond();

        var change = mockMvc.perform(patch("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + oldAccess)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("currentPassword", OLD_PASSWORD,
                        "newPassword", NEW_PASSWORD)))).andReturn();

        assertThat(change.getResponse().getStatus()).isEqualTo(204);
        assertThat(meStatus(oldAccess)).isEqualTo(401);
    }

    @Test
    @DisplayName("given forgot-password simultâneos when processa then fica exatamente 1 token "
            + "pendente")
    void givenConcurrentForgotPassword_whenProcess_thenExactlyOnePending() throws Exception {
        register();
        int requests = 8;
        var start = new CountDownLatch(1);
        var errors = new ArrayList<Throwable>();
        try (var pool = Executors.newFixedThreadPool(requests)) {
            var futures = new ArrayList<Future<?>>();
            for (int i = 0; i < requests; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    // @Async: o pedido roda no executor; a exceção nunca propaga ao chamador
                    passwordResetService.requestReset(EMAIL);
                    return null;
                }));
            }
            start.countDown();
            for (var f : futures) {
                try {
                    f.get();
                } catch (Exception e) {
                    errors.add(e);
                }
            }
        }

        assertThat(errors).isEmpty();
        // requestReset é @Async: espera o executor esvaziar (fila e threads ativas)
        await().until(() -> executor.getActiveCount() == 0
                && executor.getThreadPoolExecutor().getQueue().isEmpty());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM password_reset_tokens "
                + "WHERE used = false", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("given forgot-password real when roda o @Async then usa o pool async- e "
            + "propaga o requestId")
    void givenForgotPassword_whenAsyncRuns_thenUsesBoundedPoolWithMdc() throws Exception {
        register();
        var thread = new AtomicReference<String>();
        var requestId = new AtomicReference<String>();
        Mockito.doAnswer(i -> {
            thread.set(Thread.currentThread().getName());
            requestId.set(MDC.get("requestId"));
            return null;
        }).when(mailer).send(anyString(), anyString(), anyString(), any());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                .header("X-Request-Id", "req-async-mdc")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + EMAIL + "\"}")).andReturn();

        await().untilAsserted(() -> assertThat(thread.get()).isNotNull());
        assertThat(thread.get()).startsWith("async-");
        assertThat(requestId.get()).isEqualTo("req-async-mdc");
    }

    @Test
    @DisplayName("given índice parcial when insere 2º pendente do usuário then o banco recusa")
    void givenPendingToken_whenInsertSecond_thenDatabaseRejects() throws Exception {
        register();
        var userId = jdbc.queryForObject("SELECT id FROM users", UUID.class);
        jdbc.update("INSERT INTO password_reset_tokens(user_id, token_hash, expires_at) "
                + "VALUES (?, 'h1', now() + interval '1 hour')", userId);
        // Usado não conta como pendente
        jdbc.update("INSERT INTO password_reset_tokens(user_id, token_hash, expires_at, used) "
                + "VALUES (?, 'h2', now() + interval '1 hour', true)", userId);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO password_reset_tokens(user_id, token_hash, expires_at) "
                + "VALUES (?, 'h3', now() + interval '1 hour')", userId))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("given tokens expirados e válidos when roda a limpeza then remove só os "
            + "expirados, em lote")
    void givenExpiredTokens_whenCleanup_thenRemovesOnlyExpired(CapturedOutput output)
            throws Exception {
        register();
        var userId = jdbc.queryForObject("SELECT id FROM users", UUID.class);
        // O cadastro deixou 1 refresh token válido; soma expirados (mais que 1 lote) e reset
        jdbc.update("INSERT INTO refresh_tokens(user_id, token_hash, expires_at) "
                + "SELECT ?, 'expired-' || g, now() - interval '1 day' "
                + "FROM generate_series(1, ?) g", userId, ExpiredTokenCleaner.BATCH_SIZE + 10);
        jdbc.update("INSERT INTO password_reset_tokens(user_id, token_hash, expires_at, used) "
                + "VALUES (?, 'r-expired', now() - interval '1 minute', true), "
                + "(?, 'r-valid', now() + interval '1 hour', false)", userId, userId);

        cleaner.cleanExpiredTokens();

        assertThat(jdbc.queryForList("SELECT token_hash FROM refresh_tokens", String.class))
                .hasSize(1).noneMatch(h -> h.startsWith("expired-"));
        assertThat(jdbc.queryForList("SELECT token_hash FROM password_reset_tokens",
                String.class)).containsExactly("r-valid");
        assertThat(output.getOut())
                .contains("refreshTokens=" + (ExpiredTokenCleaner.BATCH_SIZE + 10))
                .contains("tokensDeRedefinicao=1");
    }

    @Test
    @DisplayName("given application.yml when sobe then o executor @Async é pool limitado com "
            + "fila e descarta com WARN ao saturar")
    void givenConfig_whenStart_thenBoundedExecutorDiscardsWhenSaturated(CapturedOutput output) {
        var pool = executor.getThreadPoolExecutor();
        assertThat(pool.getCorePoolSize()).isEqualTo(2);
        assertThat(pool.getMaximumPoolSize()).isEqualTo(4);
        assertThat(pool.getQueue().remainingCapacity()
                + pool.getQueue().size()).isEqualTo(100);
        assertThat(executor.getThreadNamePrefix()).isEqualTo("async-");

        var release = new CountDownLatch(1);
        Runnable blocker = () -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        try {
            // 4 threads ocupadas + 100 na fila; a próxima excede e é descartada
            for (int i = 0; i < 4 + 100 + 1; i++) {
                executor.execute(blocker);
            }
            assertThat(output.getOut()).contains("Tarefa assíncrona descartada");
            assertThat(pool.getQueue().size()).isEqualTo(100);
        } finally {
            release.countDown();
        }
    }
}

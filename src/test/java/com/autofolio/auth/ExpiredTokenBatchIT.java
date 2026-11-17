package com.autofolio.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.autofolio.AbstractPostgresIT;
import com.autofolio.auth.repository.PasswordResetTokenRepository;
import com.autofolio.auth.repository.RefreshTokenRepository;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/** Executa o SQL nativo dos deleteExpiredBatch no Postgres real (limit, ordem, skip locked). */
@SpringBootTest
@ActiveProfiles("dev")
@Tag("integration")
@DisplayName("Testes de Integração - deleteExpiredBatch (Postgres via Testcontainers)")
class ExpiredTokenBatchIT extends AbstractPostgresIT {

    private static final int EXPIRED = 5;
    private static final int LIMIT = 2;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;
    @Autowired
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Autowired
    private JdbcTemplate jdbc;

    private UUID userId;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM password_reset_tokens");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM user_profiles");
        jdbc.update("DELETE FROM users");
        jdbc.update("INSERT INTO users(name,email,password_hash,slug) "
                + "VALUES ('U','batch@teste.com','x','batch-u')");
        userId = jdbc.queryForObject("SELECT id FROM users", UUID.class);
    }

    @Test
    @DisplayName("given refresh tokens expirados e vigentes when deleteExpiredBatch then remove "
            + "até o limit por lote e mantém os vigentes")
    void givenRefreshTokens_whenDeleteExpiredBatch_thenRespectsLimitAndKeepsValid() {
        jdbc.update("INSERT INTO refresh_tokens(user_id, token_hash, expires_at) "
                + "SELECT ?, 'expired-' || g, now() - interval '1 day' "
                + "FROM generate_series(1, ?) g", userId, EXPIRED);
        jdbc.update("INSERT INTO refresh_tokens(user_id, token_hash, expires_at) "
                + "VALUES (?, 'valid-1', now() + interval '1 day'), "
                + "(?, 'valid-2', now() + interval '1 day')", userId, userId);
        var now = OffsetDateTime.now();

        assertThat(refreshTokenRepository.deleteExpiredBatch(now, LIMIT)).isEqualTo(2);
        assertThat(refreshTokenRepository.deleteExpiredBatch(now, LIMIT)).isEqualTo(2);
        assertThat(refreshTokenRepository.deleteExpiredBatch(now, LIMIT)).isEqualTo(1);
        assertThat(refreshTokenRepository.deleteExpiredBatch(now, LIMIT)).isZero();

        assertThat(jdbc.queryForList("SELECT token_hash FROM refresh_tokens ORDER BY token_hash",
                String.class)).containsExactly("valid-1", "valid-2");
    }

    @Test
    @DisplayName("given tokens de redefinição expirados, usados e pendentes when "
            + "deleteExpiredBatch then remove só os expirados, por lote, e mantém os vigentes")
    void givenResetTokens_whenDeleteExpiredBatch_thenRespectsLimitAndKeepsValid() {
        // Expirados já usados (o índice único parcial admite só 1 pendente por usuário, que fica
        // para o vigente)
        jdbc.update("INSERT INTO password_reset_tokens(user_id, token_hash, expires_at, used) "
                + "SELECT ?, 'expired-' || g, now() - interval '1 hour', true "
                + "FROM generate_series(1, ?) g", userId, EXPIRED);
        jdbc.update("INSERT INTO password_reset_tokens(user_id, token_hash, expires_at, used) "
                + "VALUES (?, 'valid-pending', now() + interval '1 hour', false), "
                + "(?, 'valid-used', now() + interval '1 hour', true)", userId, userId);
        var now = OffsetDateTime.now();

        assertThat(passwordResetTokenRepository.deleteExpiredBatch(now, LIMIT)).isEqualTo(2);
        assertThat(passwordResetTokenRepository.deleteExpiredBatch(now, LIMIT)).isEqualTo(2);
        assertThat(passwordResetTokenRepository.deleteExpiredBatch(now, LIMIT)).isEqualTo(1);
        assertThat(passwordResetTokenRepository.deleteExpiredBatch(now, LIMIT)).isZero();

        assertThat(jdbc.queryForList("SELECT token_hash FROM password_reset_tokens "
                + "ORDER BY token_hash", String.class))
                .containsExactly("valid-pending", "valid-used");
    }
}

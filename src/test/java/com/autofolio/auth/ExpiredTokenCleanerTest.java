package com.autofolio.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.autofolio.auth.repository.PasswordResetTokenRepository;
import com.autofolio.auth.repository.RefreshTokenRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
@DisplayName("Testes Unitários - ExpiredTokenCleaner")
class ExpiredTokenCleanerTest {

    private static final Instant NOW = Instant.parse("2026-01-01T03:00:00Z");
    private static final OffsetDateTime NOW_UTC = OffsetDateTime.ofInstant(NOW, ZoneOffset.UTC);
    private static final int BATCH = ExpiredTokenCleaner.BATCH_SIZE;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    private ExpiredTokenCleaner cleaner() {
        return new ExpiredTokenCleaner(refreshTokenRepository, passwordResetTokenRepository,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("given lotes cheios when limpa then repete até o lote vir incompleto e loga o "
            + "total")
    void givenFullBatches_whenClean_thenRepeatsUntilPartialBatch(CapturedOutput output) {
        when(refreshTokenRepository.deleteExpiredBatch(NOW_UTC, BATCH))
                .thenReturn(BATCH, BATCH, 5);
        when(passwordResetTokenRepository.deleteExpiredBatch(NOW_UTC, BATCH)).thenReturn(3);

        cleaner().cleanExpiredTokens();

        verify(refreshTokenRepository, times(3)).deleteExpiredBatch(NOW_UTC, BATCH);
        verify(passwordResetTokenRepository, times(1)).deleteExpiredBatch(NOW_UTC, BATCH);
        assertThat(output.getOut()).contains("refreshTokens=" + (2 * BATCH + 5))
                .contains("tokensDeRedefinicao=3");
    }

    @Test
    @DisplayName("given nada expirado when limpa then não loga")
    void givenNothingExpired_whenClean_thenDoesNotLog(CapturedOutput output) {
        cleaner().cleanExpiredTokens();

        assertThat(output.getOut()).doesNotContain("Limpeza de tokens");
    }

    @Test
    @DisplayName("given falha na limpeza de refresh when limpa then loga ERROR e ainda limpa os "
            + "tokens de redefinição")
    void givenRefreshFailure_whenClean_thenStillCleansResetTokens(CapturedOutput output) {
        when(refreshTokenRepository.deleteExpiredBatch(NOW_UTC, BATCH))
                .thenThrow(new IllegalStateException("db"));
        when(passwordResetTokenRepository.deleteExpiredBatch(NOW_UTC, BATCH)).thenReturn(2);

        assertThatCode(() -> cleaner().cleanExpiredTokens()).doesNotThrowAnyException();

        verify(passwordResetTokenRepository).deleteExpiredBatch(NOW_UTC, BATCH);
        assertThat(output.getOut()).contains("ERROR").contains("tabela=refresh_tokens")
                .contains("IllegalStateException").contains("tokensDeRedefinicao=2");
    }
}

package com.autofolio.auth;

import com.autofolio.auth.repository.PasswordResetTokenRepository;
import com.autofolio.auth.repository.RefreshTokenRepository;
import com.autofolio.shared.exception.ExceptionSummary;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.function.IntSupplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Limpeza agendada de refresh tokens e tokens de redefinição de senha expirados, em lotes (cada
 * lote é uma transação curta). Roda em todas as instâncias: o DELETE é idempotente, então
 * execuções simultâneas só disputam linhas sem efeito colateral (sem ShedLock, dependência nova).
 * Horário em {@code app.token-cleanup.cron}, no fuso do negócio.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExpiredTokenCleaner {

    static final int BATCH_SIZE = 1000;

    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final Clock clock;

    /**
     * Execução agendada. Falha de uma tabela não impede a limpeza da outra nem derruba o agendador.
     */
    @Scheduled(cron = "${app.token-cleanup.cron}", zone = "${business.zone}")
    public void cleanExpiredTokens() {
        var now = OffsetDateTime.now(clock);
        int refresh = purge("refresh_tokens",
                () -> refreshTokenRepository.deleteExpiredBatch(now, BATCH_SIZE));
        int reset = purge("password_reset_tokens",
                () -> passwordResetTokenRepository.deleteExpiredBatch(now, BATCH_SIZE));
        if (refresh > 0 || reset > 0) {
            log.info("Limpeza de tokens expirados (refreshTokens={}, tokensDeRedefinicao={})",
                    refresh, reset);
        }
    }

    private int purge(String table, IntSupplier batch) {
        int total = 0;
        try {
            int removed;
            do {
                removed = batch.getAsInt();
                total += removed;
            } while (removed == BATCH_SIZE);
        } catch (RuntimeException e) {
            log.error("Falha na limpeza de tokens expirados (tabela={}, removidosAteAqui={}): {}",
                    table, total, ExceptionSummary.describe(e));
            log.debug("Stacktrace da falha na limpeza (tabela={})", table, e);
        }
        return total;
    }
}

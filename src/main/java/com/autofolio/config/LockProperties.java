package com.autofolio.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Tempo máximo de espera por um lock de linha ({@code app.lock.timeout}). Passado dele, a
 * operação vira 409 em vez de prender a requisição e a conexão do pool.
 */
@ConfigurationProperties(prefix = "app.lock")
public record LockProperties(Duration timeout) {

    /**
     * Exige um timeout positivo (o default fica no application.yml).
     */
    public LockProperties {
        if (timeout == null || timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("app.lock.timeout deve ser maior que zero");
        }
    }
}

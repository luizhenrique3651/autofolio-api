package com.autofolio.shared.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Formato único dos valores das respostas: dinheiro com 2 casas e instantes em UTC. A entidade
 * recém-gravada (POST/PUT) tem a escala e o offset do processo, e a relida do banco tem os do
 * banco; normalizar no DTO faz o mesmo veículo sair igual em qualquer endpoint.
 */
public final class ResponseFormat {

    private static final int MONEY_SCALE = 2;

    private ResponseFormat() {
    }

    /**
     * Valor monetário com escala 2 (ex.: {@code 95000} vira {@code 95000.00}); nulo continua nulo.
     */
    public static BigDecimal money(BigDecimal value) {
        return value == null ? null : value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }

    /**
     * Mesmo instante em UTC (offset {@code Z}); nulo continua nulo.
     */
    public static OffsetDateTime utc(OffsetDateTime value) {
        return value == null ? null : value.withOffsetSameInstant(ZoneOffset.UTC);
    }
}

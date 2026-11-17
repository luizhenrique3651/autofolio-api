package com.autofolio.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Testes Unitários - ResponseFormat")
class ResponseFormatTest {

    @Test
    @DisplayName("Dado nulo, quando formata, então continua nulo")
    void givenNull_whenFormat_thenNull() {
        assertThat(ResponseFormat.money(null)).isNull();
        assertThat(ResponseFormat.utc(null)).isNull();
    }

    @Test
    @DisplayName("Dado valores de escalas diferentes, quando money, então escala 2")
    void givenAnyScale_whenMoney_thenScaleTwo() {
        assertThat(ResponseFormat.money(new BigDecimal("95000")).toPlainString())
                .isEqualTo("95000.00");
        assertThat(ResponseFormat.money(new BigDecimal("0")).toPlainString()).isEqualTo("0.00");
        assertThat(ResponseFormat.money(new BigDecimal("10.5")).toPlainString())
                .isEqualTo("10.50");
    }

    @Test
    @DisplayName("Dado mais de 2 casas, quando money, então arredonda HALF_UP")
    void givenExtraDigits_whenMoney_thenHalfUp() {
        assertThat(ResponseFormat.money(new BigDecimal("1.005")).toPlainString())
                .isEqualTo("1.01");
        assertThat(ResponseFormat.money(new BigDecimal("1.004")).toPlainString())
                .isEqualTo("1.00");
    }

    @Test
    @DisplayName("Dado offset local, quando utc, então mesmo instante com offset Z")
    void givenLocalOffset_whenUtc_thenSameInstantInUtc() {
        var local = OffsetDateTime.parse("2026-11-17T01:30:00-04:00");

        var result = ResponseFormat.utc(local);

        assertThat(result.getOffset()).isEqualTo(ZoneOffset.UTC);
        assertThat(result.toInstant()).isEqualTo(local.toInstant());
        assertThat(result).hasToString("2026-11-17T05:30Z");
    }
}

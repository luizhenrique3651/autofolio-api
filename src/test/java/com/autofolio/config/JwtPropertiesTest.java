package com.autofolio.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Testes Unitários - JwtProperties")
class JwtPropertiesTest {

    private static final ValidatorFactory FACTORY =
            Validation.buildDefaultValidatorFactory();
    private final Validator validator = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    @DisplayName("given secret com exatamente 32 bytes when validar then sem violações")
    void givenSecretWith32Bytes_whenValidate_thenNoViolations() {
        assertThat(validator.validate(new JwtProperties("a".repeat(32)))).isEmpty();
    }

    @Test
    @DisplayName("given secret com 31 bytes when validar then rejeita")
    void givenSecretWith31Bytes_whenValidate_thenRejected() {
        assertThat(validator.validate(new JwtProperties("a".repeat(31)))).hasSize(1);
    }

    @Test
    @DisplayName("given 15 'é' + 'a' (31 bytes) when validar then rejeita (conta bytes)")
    void givenMultibyteSecretWith31Bytes_whenValidate_thenRejected() {
        assertThat(validator.validate(new JwtProperties("é".repeat(15) + "a"))).hasSize(1);
    }

    @Test
    @DisplayName("given secret ausente ou em branco when validar then rejeita")
    void givenBlankOrNullSecret_whenValidate_thenRejected() {
        assertThat(validator.validate(new JwtProperties(null))).hasSize(1);
        assertThat(validator.validate(new JwtProperties("  "))).isNotEmpty();
    }

    @Test
    @DisplayName("given properties when toString then não expõe o secret")
    void givenProperties_whenToString_thenSecretNotExposed() {
        assertThat(new JwtProperties("segredo-super-secreto-com-32-bytes!!").toString())
                .doesNotContain("segredo-super-secreto");
    }
}

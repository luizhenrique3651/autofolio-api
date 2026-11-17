package com.autofolio.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.time.Duration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Testes Unitários - CloudinaryProperties")
class CloudinaryPropertiesTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private final Validator validator = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    private static CloudinaryProperties props(String name, String key, String secret,
            Duration connect, Duration read) {
        return new CloudinaryProperties(name, key, secret, connect, read);
    }

    @Test
    @DisplayName("given credenciais e timeouts when validar then sem violações")
    void givenValidProperties_whenValidate_thenNoViolations() {
        var props = props("c", "k", "s", Duration.ofSeconds(5), Duration.ofSeconds(15));

        assertThat(validator.validate(props)).isEmpty();
        assertThat(props.connectTimeout()).hasSeconds(5);
        assertThat(props.readTimeout()).hasSeconds(15);
    }

    @Test
    @DisplayName("given timeout ausente when validar then rejeita (cliente sem timeout é proibido)")
    void givenMissingTimeout_whenValidate_thenRejected() {
        assertThat(validator.validate(props("c", "k", "s", null, Duration.ofSeconds(1))))
                .hasSize(1);
        assertThat(validator.validate(props("c", "k", "s", Duration.ofSeconds(1), null)))
                .hasSize(1);
    }

    @Test
    @DisplayName("given credencial ausente ou em branco when validar then rejeita")
    void givenBlankCredential_whenValidate_thenRejected() {
        var t = Duration.ofSeconds(1);

        assertThat(validator.validate(props(null, "k", "s", t, t))).hasSize(1);
        assertThat(validator.validate(props("c", " ", "s", t, t))).hasSize(1);
        assertThat(validator.validate(props("c", "k", "", t, t))).hasSize(1);
    }

    @Test
    @DisplayName("given properties when toString then não expõe o api secret")
    void givenProperties_whenToString_thenSecretNotExposed() {
        var props = props("c", "k", "segredo-da-api", Duration.ofSeconds(1), Duration.ofSeconds(1));

        assertThat(props.toString()).doesNotContain("segredo-da-api");
    }
}

package com.autofolio.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.autofolio.auth.security.ActiveAccountValidator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Testes Unitários - JwtConfig")
class JwtConfigTest {

    @Test
    @DisplayName("given secret de 32 bytes when criar os beans then encoder e decoder existem")
    void givenSecretWith32Bytes_whenCreateBeans_thenBeansExist() {
        var config = new JwtConfig(new JwtProperties("a".repeat(32)));

        assertThat(config.jwtEncoder()).isNotNull();
        assertThat(config.jwtDecoder(mock(ActiveAccountValidator.class))).isNotNull();
    }

    @Test
    @DisplayName("given 16 'é' (32 bytes) when criar o encoder then aceita (conta bytes)")
    void givenMultibyteSecretWith32Bytes_whenCreateEncoder_thenAccepted() {
        var config = new JwtConfig(new JwtProperties("é".repeat(16)));

        assertThat(config.jwtEncoder()).isNotNull();
    }
}

package com.autofolio.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

@DisplayName("Testes Unitários - LockProperties")
class LockPropertiesTest {

    @Test
    @DisplayName("Dado timeout nulo, zero ou negativo, quando cria, então falha nomeando a "
            + "propriedade")
    void givenInvalidTimeout_whenCreate_thenFail() {
        for (var invalid : new Duration[] {null, Duration.ZERO, Duration.ofSeconds(-1)}) {
            assertThatThrownBy(() -> new LockProperties(invalid))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("app.lock.timeout deve ser maior que zero");
        }
    }

    @Test
    @DisplayName("Dado app.lock.timeout=750ms, quando liga, então vira Duration")
    void givenProperty_whenBind_thenDuration() {
        new ApplicationContextRunner()
                .withUserConfiguration(Config.class)
                .withPropertyValues("app.lock.timeout=750ms")
                .run(context -> assertThat(context.getBean(LockProperties.class).timeout())
                        .isEqualTo(Duration.ofMillis(750)));
    }

    @EnableConfigurationProperties(LockProperties.class)
    static class Config {
    }
}

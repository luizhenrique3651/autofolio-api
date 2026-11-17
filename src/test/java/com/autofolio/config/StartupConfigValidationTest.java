package com.autofolio.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Sobe só o binding das properties (sem datasource): a aplicação deve falhar rápido com
 * JWT_SECRET ou CLOUDINARY_* inválidos (ADR-001 §5).
 */
@DisplayName("Testes Unitários - validação de configuração na subida")
class StartupConfigValidationTest {

    private static final String[] VALID = {
            "jwt.secret=chave-de-teste-com-pelo-menos-32-caracteres!!",
            "cloudinary.cloud-name=c", "cloudinary.api-key=k", "cloudinary.api-secret=s",
            "cloudinary.connect-timeout=5s", "cloudinary.read-timeout=15s"
    };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Props.class);

    @EnableConfigurationProperties({JwtProperties.class, CloudinaryProperties.class})
    static class Props {
    }

    @Test
    @DisplayName("given configuração válida when subir then contexto inicia")
    void givenValidConfig_whenStart_thenContextStarts() {
        runner.withPropertyValues(VALID).run(ctx -> {
            assertThat(ctx).hasNotFailed();
            assertThat(ctx).hasSingleBean(JwtProperties.class);
            assertThat(ctx).hasSingleBean(CloudinaryProperties.class);
        });
    }

    @Test
    @DisplayName("given JWT_SECRET curto when subir then falha rápido")
    void givenShortJwtSecret_whenStart_thenFailsFast() {
        runner.withPropertyValues(VALID).withPropertyValues("jwt.secret=curto").run(ctx ->
                assertThat(ctx).hasFailed().getFailure()
                        .hasStackTraceContaining("JWT_SECRET deve ter no mínimo 32 bytes"));
    }

    @Test
    @DisplayName("given JWT_SECRET em branco when subir then falha rápido")
    void givenBlankJwtSecret_whenStart_thenFailsFast() {
        runner.withPropertyValues(VALID).withPropertyValues("jwt.secret=").run(ctx ->
                assertThat(ctx).hasFailed());
    }

    @Test
    @DisplayName("given CLOUDINARY_API_KEY em branco when subir then falha rápido")
    void givenBlankCloudinaryKey_whenStart_thenFailsFast() {
        runner.withPropertyValues(VALID).withPropertyValues("cloudinary.api-key=").run(ctx ->
                assertThat(ctx).hasFailed().getFailure()
                        .hasStackTraceContaining("CLOUDINARY_API_KEY é obrigatório"));
    }

    @Test
    @DisplayName("given timeout do Cloudinary ausente when subir then falha rápido")
    void givenMissingCloudinaryTimeout_whenStart_thenFailsFast() {
        runner.withPropertyValues(Arrays.copyOf(VALID, VALID.length - 1))
                .run(ctx -> assertThat(ctx).hasFailed());
    }
}

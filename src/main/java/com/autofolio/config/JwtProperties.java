package com.autofolio.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.lang.NonNull;
import org.springframework.validation.annotation.Validated;

/**
 * Segredo HS256 do JWT (jwt.secret, vindo de JWT_SECRET). Validado na subida: segredo ausente ou
 * com menos de 32 bytes impede a aplicação de iniciar (ADR-001 §5).
 *
 * @param secret chave simétrica; mínimo de 32 bytes em UTF-8
 */
@ConfigurationProperties(prefix = "jwt")
@Validated
public record JwtProperties(@NotBlank(message = "JWT_SECRET é obrigatório") String secret) {

    static final int MIN_SECRET_BYTES = 32;

    /**
     * Omite o segredo: o toString de um record não pode vazar a chave em log (ADR-001 §1.6).
     */
    @Override
    @NonNull
    public String toString() {
        return "JwtProperties[secret=***]";
    }

    /**
     * Confere o tamanho em bytes (não em caracteres). Segredo nulo é tratado pelo
     * {@code @NotBlank}.
     */
    @AssertTrue(message = "JWT_SECRET deve ter no mínimo 32 bytes")
    boolean isSecretLongEnough() {
        return secret == null || secret.getBytes(StandardCharsets.UTF_8).length >= MIN_SECRET_BYTES;
    }
}

package com.autofolio.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.lang.NonNull;
import org.springframework.validation.annotation.Validated;

/**
 * Credenciais e timeouts do cliente Cloudinary (ADR-001 §4.2 e §5). Validado na subida: sem
 * credencial ou sem timeout a aplicação não inicia (cliente de rede sem timeout é proibido).
 *
 * @param cloudName nome da conta (CLOUDINARY_CLOUD_NAME)
 * @param apiKey chave da API (CLOUDINARY_API_KEY)
 * @param apiSecret segredo da API (CLOUDINARY_API_SECRET)
 * @param connectTimeout tempo máximo para conectar
 * @param readTimeout tempo máximo de espera pela resposta do upload
 */
@ConfigurationProperties(prefix = "cloudinary")
@Validated
public record CloudinaryProperties(
        @NotBlank(message = "CLOUDINARY_CLOUD_NAME é obrigatório") String cloudName,
        @NotBlank(message = "CLOUDINARY_API_KEY é obrigatório") String apiKey,
        @NotBlank(message = "CLOUDINARY_API_SECRET é obrigatório") String apiSecret,
        @NotNull(message = "cloudinary.connect-timeout é obrigatório") Duration connectTimeout,
        @NotNull(message = "cloudinary.read-timeout é obrigatório") Duration readTimeout) {

    /**
     * Evita que o segredo da API apareça em log ou mensagem de erro via toString.
     */
    @Override
    @NonNull
    public String toString() {
        return "CloudinaryProperties[cloudName=" + cloudName + ", connectTimeout="
                + connectTimeout + ", readTimeout=" + readTimeout + "]";
    }
}

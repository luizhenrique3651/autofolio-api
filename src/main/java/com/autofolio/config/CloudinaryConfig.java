package com.autofolio.config;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração central para integração com o Cloudinary.
 * Mapeia as credenciais do ambiente e disponibiliza o bean para injeção de dependência.
 */
@Configuration
@EnableConfigurationProperties(CloudinaryProperties.class)
public class CloudinaryConfig {

    /**
     * Cliente Cloudinary configurado com as credenciais do ambiente.
     */
    @Bean
    public Cloudinary cloudinary(CloudinaryProperties properties) {
        // ObjectUtils.asMap devolve Map cru; o cast é seguro (chaves String, valores Object)
        @SuppressWarnings("unchecked")
        Map<String, Object> config = ObjectUtils.asMap(
                "cloud_name", properties.cloudName(),
                "api_key", properties.apiKey(),
                "api_secret", properties.apiSecret(),
                "secure", true
        );
        return new Cloudinary(config);
    }
}

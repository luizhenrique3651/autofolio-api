package com.autofolio.config;

import com.autofolio.shared.web.RequestIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Configuração central de segurança utilizando Spring Security 6.
 * Define políticas de acesso, CORS e estado da sessão (stateless).
 */
@Configuration
@EnableWebSecurity
@Import(FrontendConfig.class)
@RequiredArgsConstructor
public class SecurityConfig {

    /**
     * Rotas públicas: autorizadas sem token e que ignoram um Bearer inválido (ADR-001 §3.2).
     * Fonte única do {@code permitAll} e do resolver de Bearer, para as listas não divergirem.
     */
    static final String[] PUBLIC_ROUTES = {
        "/api/v1/auth/**", "/api/v1/portfolio/**", "/api-docs/**", "/swagger-ui/**",
        "/swagger-ui.html"
    };

    private final FrontendProperties frontend;

    /**
     * Define a corrente de filtros de segurança (Security Filter Chain).
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
            ObjectMapper objectMapper) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable) // Desabilita CSRF para APIs stateless
                .cors(cors -> cors.configurationSource(corsConfigurationSource())) // Configura CORS
                // API sem estado
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_ROUTES).permitAll() // Auth, portfólio e Swagger
                        .anyRequest().authenticated() // Qualquer outra rota exige autenticação
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .bearerTokenResolver(publicRoutesAwareBearerTokenResolver())
                        .authenticationEntryPoint(
                                new ProblemDetailAuthenticationEntryPoint(objectMapper))
                        .jwt(Customizer.withDefaults())) // Valida Bearer JWT (JwtDecoder HS256)
                .formLogin(AbstractHttpConfigurer::disable) // Remove formulário padrão
                .httpBasic(AbstractHttpConfigurer::disable) // Remove autenticação básica
                .build();
    }

    /**
     * Ignora o header Authorization nas rotas públicas, para que um token expirado/inválido
     * não gere 401 em rotas permitAll.
     */
    private BearerTokenResolver publicRoutesAwareBearerTokenResolver() {
        var delegate = new DefaultBearerTokenResolver();
        var publicRoutes = new OrRequestMatcher(Arrays.stream(PUBLIC_ROUTES)
                .map(AntPathRequestMatcher::new).toArray(RequestMatcher[]::new));
        return request -> publicRoutes.matches(request) ? null : delegate.resolve(request);
    }

    /**
     * Configuração de CORS (Cross-Origin Resource Sharing).
     * Permite que o frontend acesse a API de forma segura.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        var configuration = new CorsConfiguration();
        
        // Define origens permitidas baseadas na variável de ambiente
        configuration.setAllowedOrigins(List.of(frontend.url()));
        
        // Métodos HTTP permitidos
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE",
                "OPTIONS"));
        
        // Headers permitidos
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "X-Requested-With", "Accept", "Origin",
                RequestIdFilter.HEADER));

        // Permite ao frontend ler o id de rastreio devolvido pela API
        configuration.setExposedHeaders(List.of(RequestIdFilter.HEADER));
        
        // Sem allowCredentials: a API é stateless por Bearer no header Authorization, sem cookie
        // (o preflight não devolve Access-Control-Allow-Credentials)

        // Tempo que o navegador pode manter a resposta do pre-flight em cache
        configuration.setMaxAge(3600L);

        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}

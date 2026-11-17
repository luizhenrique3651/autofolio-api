package com.autofolio.auth.security;

import com.autofolio.auth.repository.AccountState;
import com.autofolio.auth.repository.UserRepository;
import com.autofolio.shared.exception.ExceptionSummary;
import com.autofolio.shared.exception.InvalidSessionException;
import com.autofolio.shared.security.CurrentUser;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Ponto único da regra "só conta ativa autentica" (AF-016; docs/backlog.md, histórico H5). Roda no
 * {@code JwtDecoder}, depois da assinatura e da expiração, só quando há Bearer (rotas públicas
 * ignoram o header).
 * Conta inexistente ou desativada, ou {@code sub} inválido, vira 401 pelo entry point do
 * resource server, com o mesmo ProblemDetail do token inválido. Falha de banco vira 503.
 *
 * <p>Também recusa o JWT emitido antes da última troca de senha
 * ({@code users.password_changed_at}; ADR-004), sem lista de tokens revogados.
 *
 * <p>Custo: uma única consulta por chave primária a cada requisição autenticada (ativa + data da
 * troca de senha). Não há cache: um TTL deixaria a conta desativada autenticar até expirar, e o
 * cache em memória exigiria dependência nova (ADR-001 §5.5).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ActiveAccountValidator implements OAuth2TokenValidator<Jwt> {

    // Genérico de propósito: o header WWW-Authenticate não revela se a conta existe
    private static final OAuth2Error INVALID_TOKEN =
            new OAuth2Error("invalid_token", "Token inválido.", null);

    private final UserRepository userRepository;

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        UUID userId;
        try {
            userId = CurrentUser.id(jwt);
        } catch (InvalidSessionException e) {
            // CurrentUser já logou o WARN
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
        }
        Optional<AccountState> state;
        try {
            state = userRepository.findAccountStateById(userId);
        } catch (DataAccessException e) {
            // Falha esperada de dependência externa (ADR-001 §1.7): 1 linha ERROR com userId e os
            // tipos da exceção e da causa raiz, sem mensagem nem stacktrace (a mensagem do driver
            // já sai no SqlExceptionHelper); a stacktrace vai para DEBUG
            log.error("Falha ao consultar a conta do usuário autenticado (userId={}, erro={})",
                    userId, ExceptionSummary.describe(e));
            log.debug("Stacktrace da falha ao consultar a conta (userId={})", userId, e);
            throw new AccountLookupUnavailableException(e);
        }
        if (state.isEmpty() || !state.get().active()) {
            log.warn("Acesso recusado: conta inexistente ou desativada (userId={})", userId);
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
        }
        if (issuedBeforePasswordChange(jwt, state.get().passwordChangedAt())) {
            log.warn("Acesso recusado: token emitido antes da troca de senha (userId={})",
                    userId);
            return OAuth2TokenValidatorResult.failure(INVALID_TOKEN);
        }
        return OAuth2TokenValidatorResult.success();
    }

    /**
     * O {@code iat} do JWT tem precisão de segundos; o instante da troca é truncado para segundos
     * antes de comparar, para que o token emitido no login logo após a troca (mesmo segundo) não
     * seja recusado. Custo: um token emitido no mesmo segundo, antes da troca, ainda passa.
     */
    private static boolean issuedBeforePasswordChange(Jwt jwt, OffsetDateTime passwordChangedAt) {
        if (passwordChangedAt == null) {
            return false;
        }
        Instant issuedAt = jwt.getIssuedAt();
        // Token sem iat não é emitido por esta API; com senha já trocada, não há como provar
        return issuedAt == null
                || issuedAt.isBefore(passwordChangedAt.toInstant().truncatedTo(ChronoUnit.SECONDS));
    }
}

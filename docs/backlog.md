# Backlog técnico

Pendências, hardening e débitos técnicos da AutoFolio API que não pertencem a um card do roadmap em andamento. Origem: Action Items da [ADR-001](adr/ADR-001-padroes-obrigatorios-de-engenharia.md) e a avaliação geral do tech lead (chore de 2026-11-09).

**Prioridade:** Alta (bloqueia ou expõe risco real), Média (qualidade/robustez), Baixa (hardening ou conveniência).
**Status:** Aberto, Decidido (aprovado, ainda não implementado), Em andamento, Feito.

## Pendências abertas

### Segurança

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 1 | Guardar o refresh token como hash SHA-256 (alinha com ADR-001 §3.4; hoje é UUID em texto na tabela) | Alta | Sprint 2/3, card de segurança próprio | Aberto |
| 2 | Invalidar o access token após a redefinição de senha (blacklist ou versionamento de token) | Média | Sprint 3 | Aberto |
| 3 | Rate limit no forgot-password e limites do executor `@Async` | Média | Hardening, antes do go-live | Aberto |
| 4 | Rate limit nos endpoints que confirmam senha (`DELETE /users/me`, `PATCH /users/me/password`), junto com o do login | Média | Hardening, antes do go-live | Aberto |
| 5 | Índice único parcial para tokens de reset pendentes por usuário (forgot-password simultâneo) | Baixa | Sprint 3 | Aberto |
| 6 | Limpeza global agendada (`@Scheduled`) de tokens expirados, com índice em `expires_at` | Baixa | Sprint 3 | Aberto |
| 7 | `allowCredentials(true)` no CORS (`SecurityConfig`) sem uso real: a API é stateless por Bearer, sem cookie; remover ou justificar | Baixa | Hardening | Aberto |
| 8 | Endpoint de reativação de conta e anonimização LGPD | Média | Sprint 4 (clientes/LGPD) | Aberto |

### Build e qualidade

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 9 | Chore de build: `maven-failsafe-plugin` (os `*IT` rodarem em `mvn verify`), agente do Mockito (`-javaagent` no surefire, usando `@{argLine}` para não sobrescrever o agente do JaCoCo), `@ConfigurationProperties` validado no `JwtConfig` e no `CloudinaryConfig` (como o `FrontendProperties`), `maven-enforcer-plugin` com Java `[21,22)` (o Maven do Homebrew roda em Java 26 e quebra o Byte Buddy) e `-Xlint:all` + `showWarnings` no compilador (ADR-001 §7.2) | Alta | Antes da AF-043 (CI) | Aberto |
| 9b | ITs sensíveis a carga do host: `ForgotPasswordQaIT` (limite fixo de 1 s em `doesNotWaitForSmtp` e `await()` com timeout padrão de 10 s) e `ResetPasswordIT.newRequestInvalidatesPreviousAndCleansUp` (`await()`) falharam com o host em load ~7 a 15 e o Docker lento, sem erro funcional (QA da chore pré-AF-017). Definir timeout explícito do Awaitility (ex.: `Awaitility.setDefaultTimeout` no `AbstractPostgresIT`) e trocar o limite de 1 s por verificação que não dependa de relógio (ex.: SMTP bloqueado por latch) | Média | Antes da AF-043 (CI) | Aberto |
| 10c | Limpeza de SpotBugs pré-existente: `EI_EXPOSE_REP`/`EI_EXPOSE_REP2` (7x: `RefreshToken`, `PasswordResetToken`, `UserProfile`, `SessionRevoker`, `TokenService`… + 6 da AF-018: `VehicleDetailDto:21` photos/expenses, falso positivo, listas já imutáveis via `toList()`, e `VehicleController:40`, service injetado) e `CT_CONSTRUCTOR_THROW` (`PasswordResetMailer:49`, `JwtConfig:35`) | Baixa | Limpeza de SpotBugs | Aberto |
| 10 | Índices redundantes `idx_users_email` e `idx_users_slug` (as colunas já têm índice único) e `idx_vehicles_user_id` (V1; coberto pelo índice `(user_id, status, created_at)` da V7). Se a listagem sem filtro de status pesar, criar `(user_id, created_at DESC) WHERE deleted_at IS NULL` | Baixa | Próxima migration de índices | Aberto |

### Arquitetura e módulos

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 12 | Mover entidades e repositórios de usuário/perfil/tokens de `auth` para o pacote `user` | Média | Sprint 5, antes do portfólio | Aberto |
| 13 | Storage genérico em `shared/media` (hoje `ProfilePhotoStorage` é específico do perfil) e limites multipart por endpoint | Média | AF-020 (fotos de veículo) | Aberto |
| 14 | `vehicle_photos` sem `public_id` do Cloudinary e sem `UNIQUE(vehicle_id, position)`; migration necessária para apagar a mídia e garantir a ordem | Alta | AF-020 | Aberto |
| 15 | `cashflow_category`: o enum do banco usa `SALE`, o card da AF-022 pede `VENDA`; alinhar antes de implementar | Média | AF-022 | Aberto |
| 25 | AF-022 (cashflow x veículo): o cashflow não deve vincular lançamento a veículo removido (soft delete) e exibe o vínculo como removido; o `vehicle` passa a ler despesas via serviço/projeção do cashflow (hoje `VehicleService`/`VehicleDetailDto` usam repositório e entidade do cashflow); remover `@Immutable` de `CashFlowEntry` (e de `VehiclePhoto` na AF-020); teto/paginação das despesas no detalhe do veículo | Média | AF-022 / AF-020 | Aberto |
| 26 | AF-020: fotos de veículo soft-deleted (AF-018) permanecem no Cloudinary; definir a limpeza da mídia | Média | AF-020 | Aberto |
| 27 | Extrair a validação de `page`/`size`/`sort` do `VehicleService` para um helper em `shared/web` antes da próxima listagem paginada | Baixa | Próxima listagem paginada | Aberto |
| 28 | `findActiveForUpdate` (PUT) sem lock timeout: se configurado, mapear o timeout de lock para 409 (senão vira 500) | Baixa | Sprint 3 | Aberto |
| 29 | Serialização inconsistente do veículo: POST/PUT devolvem `askingPrice` sem escala (`95000`) e timestamps com offset local (`-04:00`), enquanto GET/PATCH devolvem `95000.00` e `Z` (`VehicleResponse.from` usa a entidade em memória, sem refresh). Uniformizar (escala fixa no DTO e timestamps em UTC) | Baixa | Próxima task de vehicle (AF-020) | Aberto |
| 31 | Fluxo de PR (ADR-001 §8.7) suspenso enquanto o `gh` não estiver autenticado: por decisão do dono (2026-11-16), os lotes são commitados direto na `develop` local, com a identidade dele, sem PR e sem push. Retomar branch + PR quando o `gh auth login` for feito (e liberar commit/push dos agentes em `.claude/settings.local.json`) | Média | Assim que o dono autenticar o `gh` | Aberto |
| 16 | Sprint 3: o portfólio público deve filtrar `active=true` | Média | Sprint 3 | Aberto |

### Infra e deploy

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 17 | Liberar `/actuator/health` para monitoramento externo | Média | AF-042 / AF-046 | Aberto |
| 18 | Limitar o corpo das requisições no Nginx (`client_max_body_size` ~6 MB): o `server.tomcat.max-swallow-size` de 10 MB drena até 10 MB de requisição não autenticada | Média | AF-042 | Aberto |
| 19 | `server.forward-headers-strategy` (framework ou native), para `Location` e URLs geradas usarem host e scheme públicos atrás do Nginx/TLS | Média | AF-042 | Aberto |
| 20 | Retry com backoff no upload ao Cloudinary (Spring Retry) | Baixa | Sprint 3 (fotos) | Decidido: aprovado (ADR-001 §5.5), entra na AF-020, com `spring-retry` + `spring-aspects`; retry curto com backoff exponencial só em falha transitória (timeout, 5xx), nunca em 4xx |
| 21 | Limpeza das fotos antigas de perfil no Cloudinary (o upload novo não apaga a anterior, conforme a AF-014) | Baixa | Sprint 3 (fotos) | Aberto |
| 22 | Limitar uploads concorrentes por usuário | Baixa | Hardening | Aberto |

### Processo

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|

## Histórico (feito)

| # | Item | Resolução |
|---|---|---|
| H1 | Checkstyle com `google_checks` e zero violações | Plugin no build, [ADR-002](adr/ADR-002-estilo-de-codigo-checkstyle-google-4-espacos.md) |
| H2 | Isolar o `CloudinaryIntegrationTest` da rede externa | `@Tag("external")` + profile `external-tests` |
| H3 | `detail` dos erros do Spring em português | `messages.properties` (`problemDetail.<FQCN>`), AF-015 |
| H4 | Tipar o `Map` cru do `CloudinaryConfig` | Cast isolado com `@SuppressWarnings` pontual, AF-014 |
| H5 | Centralizar a checagem de conta ativa | `ActiveAccountValidator` no `JwtDecoder`, AF-016 |
| H6 | Logs de negócio de cadastro, login recusado, refresh recusado e corrida do 1º upload (ADR-001 §1) | Chore da avaliação geral |
| H7 | `ddl-auto: validate` na configuração base (valida entidade x migration também nos ITs) | Chore da avaliação geral |
| H8 | JaCoCo com relatório no `mvn test` e check de 80% (linhas e branches) nos `*Service` no `mvn verify` | Chore da avaliação geral |
| H9 | Migration V7: `NOT NULL` em `vehicles.status` | V7, AF-017 |
| H10 | `vehicles.deleted_at` para o soft delete e listagem compatível | V7/AF-017 (coluna e filtro); `DELETE` da AF-018 preenche `deleted_at` só para DRAFT |
| H11 | Índice `(user_id, status, created_at)` em `vehicles` para a listagem do vendedor | V7, AF-017 (índice parcial `WHERE deleted_at IS NULL`) |
| H12 | Retomar o fluxo `feature/AF-XXX` → PR → `develop` | Decidido: volta a partir da AF-020 (ADR-001 §8.7) |
| H13 | Branch de produção `master` x `main` do roadmap (AF-001) | Decidido: mantém `master` (desvio da AF-001 registrado na ADR-001) |
| H14 | Padrão de nome `given_when_then` x `should*` | Decidido: `given_when_then` em testes novos; os antigos migram quando a classe for alterada (ADR-001 §6.8) |

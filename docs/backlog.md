# Backlog técnico

Pendências, hardening e débitos técnicos da AutoFolio API que não pertencem a um card do roadmap em andamento. Origem: Action Items da [ADR-001](adr/ADR-001-padroes-obrigatorios-de-engenharia.md) e a avaliação geral do tech lead (chore de 2026-11-09).

**Prioridade:** Alta (bloqueia ou expõe risco real), Média (qualidade/robustez), Baixa (hardening ou conveniência).
**Status:** Aberto, Decidido (aprovado, ainda não implementado), Em andamento, Feito.

## Pendências abertas

### Build e qualidade

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 9f | Migrar `FrontendProperties` e `BusinessProperties` para `@Validated` (Bean Validation), unificando o padrão com `JwtProperties` e `CloudinaryProperties` | Baixa | Limpeza de configuração | Aberto |

### Arquitetura e módulos

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 32 | `deleteExpiredBatch` (refresh e reset): ordenar o lote por `expires_at` em vez de `id` (com `skip locked` a ordem por id não serve mais contra deadlock, e `expires_at` usa o índice da V8). Adiado: volume atual desprezível e mexer agora reabriria o ciclo (rev-perf/techlead, lote L2) | Baixa | Hardening | Aberto |
| 34 | Hard delete de usuário (se vier a existir): a FK `fk_vehicle_user` não tem índice total em `vehicles(user_id)` (o da V7 é parcial) e a checagem varre a tabela. Criar `vehicles(user_id)` total ou aceitar o seq scan | Baixa | Quando houver exclusão de conta | Aberto |
| 35 | Ciclo de pacotes `auth` ↔ `user` (criado pelo #12, H28): `auth` → `user` (entidades e repositórios) e `user` → `auth` (`UserService` usa `SessionRevoker` e `TokenService`: revogação e emissão de token na troca de senha/exclusão). Funciona e nenhuma ADR proíbe. Saída: orquestrar troca de senha/exclusão a partir de `auth`, ou uma porta em `user` implementada por `auth` (cobrindo também a emissão de token, não só a revogação) | Baixa | Hardening | Aberto |

### Processo

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 31 | Fluxo de PR (ADR-001 §8.7) suspenso enquanto o `gh` não estiver autenticado: por decisão do dono (2026-11-16), os lotes são commitados direto na `develop` local, com a identidade dele, sem PR e sem push. Retomar branch + PR quando o `gh auth login` for feito (e liberar commit/push dos agentes em `.claude/settings.local.json`) | Média | Assim que o dono autenticar o `gh` | Aberto |

## Absorvidos em cards (pendentes)

Itens que saíram da lista aberta porque um card do roadmap revisado os cumpre. Vão ao Histórico só na entrega do card; até lá continuam pendentes.

| Item | Card | Observação |
|---|---|---|
| #3, #4: rate limit (forgot-password, `DELETE /users/me`, `PATCH /users/me/password`, login) | Absorvido na AF-043 (`limit_req` do Nginx), verificado na AF-040; o contato da AF-032 usa o mesmo mecanismo; mecanismo pendente de D1 | pendente |
| #13: storage genérico em `shared/media` e limite multipart por endpoint | Absorvido na AF-020 | pendente |
| #14: `public_id` e `UNIQUE(vehicle_id, position)` em `vehicle_photos` | Absorvido na AF-020 (migration nova) | pendente |
| #15: `SALE` x `VENDA` no cashflow | Absorvido na AF-022: mantém `SALE`; desvio registrado na ADR-001 | pendente |
| #16: portfólio público só com `active=true` | Absorvido na AF-030/031 | pendente |
| #17: `/actuator/health` público | Absorvido na AF-042 (consumido pela AF-046) | pendente |
| #18: `client_max_body_size` no Nginx | Absorvido na AF-043 | pendente |
| #19: `server.forward-headers-strategy` | Absorvido na AF-043 | pendente |
| #20: Spring Retry no upload ao Cloudinary (só timeout/5xx) | Absorvido na AF-020 (aprovação da ADR-001 §5.5 mantida) | pendente |
| #21: limpeza da foto antiga de perfil | Absorvido na AF-021 | pendente |
| #22: limite de uploads concorrentes por usuário | Absorvido na AF-020 | pendente |
| #25: `@Immutable` em `VehiclePhoto`/`CashFlowEntry`, vínculo a veículo removido, despesas do detalhe via serviço do cashflow com teto | Absorvido na AF-020 (`VehiclePhoto`), AF-022 (`CashFlowEntry`, vínculo) e AF-026 (despesas via serviço) | pendente |
| #26: mídia de veículo soft-deleted | Absorvido na AF-020/021 | pendente |
| #27: helper de paginação em `shared/web` | Absorvido na AF-024 | pendente |
| 9e: `-javaagent` do `byte-buddy-agent` com cache limpo | Absorvido na AF-044 (CI) | pendente |
| #8: reativação e anonimização LGPD do vendedor | Virou a decisão D3 (card novo na Sprint 4) | pendente |
| 9c: `maven-enforcer-plugin` | Virou a decisão D2 | pendente |
| #33: forgot-password concorrente loga ERROR esperado de `uq_password_reset_tokens_pending_user` (alertas: filtrar o ERROR ou evitar a violação; vários e-mails em pedidos simultâneos) | AF-046 | pendente: fica aberto na AF-046 |

## Decisões do dono

Cada item tem opções e recomendação; a decisão do dono vira ADR ou emenda de ADR e o item sai daqui. Contexto: revisão do roadmap (`doc/AutoFolio_Roadmap_Revisado.md`).

| # | Decisão | Opções | Recomendação | Afeta |
|---|---|---|---|---|
| D1 | Onde implementar o rate limit (login, forgot-password, `DELETE /users/me`, `PATCH /users/me/password`, contato do portfólio; ex-#3 e #4) | (a) Nginx `limit_req`; (b) Bucket4j na aplicação (dependência nova, ADR-001 §5.5) | **(a) Nginx**: sem dependência nova, barra antes do Tomcat, uma só configuração; limite por IP da conexão no Nginx (a borda), sem depender de `X-Forwarded-*`. Bucket4j só se um dia for preciso limitar por usuário | AF-032, AF-040, AF-043 |
| D2 | `maven-enforcer-plugin` com Java `[21,22)` (ex-9c; o Maven do Homebrew roda em Java 26 e quebra o Byte Buddy). Plugin novo, ADR-001 §5.5 | (a) aprovar; (b) manter só a orientação no README/AGENTS.md | **(a) aprovar**, antes da AF-044 (CI): falha rápida e mensagem clara em vez de erro obscuro do Mockito | AF-044 |
| D3 | Reativação e anonimização LGPD da conta do vendedor (ex-#8) | (a) só desativação reativável; (b) desativação reativável por 30 dias e anonimização por job agendado; (c) anonimização imediata | **(b)**, como card novo na Sprint 4: `DELETE /users/me` já desativa; reativação por login/endpoint dentro de 30 dias; após o prazo, job no molde do `ExpiredTokenCleaner` anonimiza (preserva vendas e clientes do vendedor sem dado pessoal) | card novo (Sprint 4), AF-030/031 (conta inativa → 404) |
| D4 | Thymeleaf nos templates de e-mail (AF-033). Dependência nova, ADR-001 §5.5 | (a) aprovar `spring-boot-starter-thymeleaf`; (b) templates em `String`/text block no código | **(a) aprovar**: é o previsto no card, escapa HTML por padrão e separa texto de código | AF-033 |
| D5 | Branches antigas `feature/AF-009`..`013` e `feature/login` | (a) apagar após confirmar que estão na `develop`; (b) manter | **(a)**, local e remoto, depois de `git branch --merged develop` confirmar cada uma | housekeeping |
| D6 | Versionar o roadmap revisado em `docs/` (hoje em `doc/`, gitignorado) | (a) versionar; (b) manter fora do git | **(a)** se o dono não considerar o conteúdo sensível: os cards são fonte para os agentes e hoje só existem na máquina dele. Se (b), manter o cache em texto atualizado | AGENTS.md §5, README |
| D7 | Biblioteca de exportação CSV/PDF (AF-037). Dependência nova, ADR-001 §5.5 | (a) CSV manual (sem lib) + OpenPDF (LGPL/MPL, fork do iText 4); (b) OpenCSV + OpenPDF; (c) iText 7+ (AGPL, exige licença comercial para uso fechado) | **(a)**: CSV com BOM e escape é trivial de escrever e testar, só o PDF precisa de lib; OpenPDF tem licença compatível com produto fechado. Evitar iText 7+ pela AGPL | AF-037, AF-038 |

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
| H15 | Chore de build (#9): `mvn verify` roda `*Test` e `*IT` no surefire, sem failsafe (`includes` com `**/*IT.java`); `@{argLine}` preserva o agente do JaCoCo e o `byte-buddy-agent` (transitivo do Mockito, o `mockito-core` 5.11 não tem `Premain`) entra como `-javaagent`; `JwtProperties` e `CloudinaryProperties` com `@ConfigurationProperties` + `@Validated` (a app não sobe com `JWT_SECRET` menor que 32 bytes nem com `CLOUDINARY_*` ou timeouts ausentes; `StartupConfigValidationTest`); `-Xlint:all,-processing,-classfile` + `showWarnings` + `proc=full` no compilador e `serialVersionUID` nas 10 exceções. **Ficou fora:** `maven-enforcer-plugin` (9c) e os 5 warnings de JSR-305 (H18, ignorados) (lote L1) |
| H16 | ITs sensíveis a carga (#9b) | `Awaitility.setDefaultTimeout(30 s)` e poll de 50 ms no `AbstractPostgresIT`; `ForgotPasswordQaIT` troca o limite de 1 s por latch (SMTP preso, a resposta 202 volta antes do envio terminar, sem relógio) (lote L1) |
| H17 | Limpeza de SpotBugs (#10c) | `CT_CONSTRUCTOR_THROW`: `JwtConfig` sem validação no construtor (vai para `JwtProperties`) e `PasswordResetMailer` `final`. `EI_EXPOSE_REP`: real corrigido em `UserProfile.specialties` (cópia defensiva no getter e no setter). **Falsos positivos que ficam:** `VehicleDetailDto` (listas já imutáveis via `toList()`), beans injetados (`TokenService`, `SessionRevoker`, `VehicleController`: dependência do Spring, não estado mutável) e a associação JPA `user` em `RefreshToken`/`PasswordResetToken`/`UserProfile` (entidade gerenciada). O SpotBugs não roda no build (sem plugin); a verificação foi por leitura (lote L1) |
| H18 | 5 warnings do `javac` de JSR-305 ausente (antigo 9d) | Decidido: ignorado. Não são warnings novos (ADR-001 §7.2); tirar os `@NonNull` dos overrides reabriria a inspeção do IntelliJ (§7.1); o `jsr305` seria dependência nova (§5.5) e foi abandonado. Somem na migração para Spring 7/JSpecify (lote L1) |
| H19 | Refresh token guardado como hash SHA-256 (#1) | V8: coluna `token_hash`; o cru só existe com o cliente e nunca vai a banco nem log (ADR-001 §3.4). Tokens existentes apagados (aceitável antes do go-live; registrado no README) (lote L2) |
| H20 | Invalidar o access token após a troca de senha (#2) | `users.password_changed_at` (V8) lido na mesma consulta do `ActiveAccountValidator`, que recusa JWT com `iat` anterior; vale para reset e troca autenticada. Sem blacklist; [ADR-004](adr/ADR-004-invalidar-access-token-apos-troca-de-senha.md) (lote L2) |
| H21 | Índice único parcial de reset pendente por usuário (#5) | V8 `uq_password_reset_tokens_pending_user`; `requestReset` trata a violação como pedido simultâneo (1 pendente), com IT (lote L2) |
| H22 | Limpeza agendada de tokens expirados (#6) | `ExpiredTokenCleaner` (`@Scheduled`, lotes de 1000, cron em `app.token-cleanup.cron`) e índices em `expires_at` (V8); testes unitário e IT (lote L2) |
| H23 | Limites do executor `@Async` (#3, parte executor) | `applicationTaskExecutor` em pool (2 threads; cresce até 4 só com a fila de 100 cheia) via `spring.task.execution.*`; saturação descarta a tarefa com WARN (política em código, o Boot não tem propriedade para ela). O rate limit do forgot-password segue no #3 (AF-043) (lote L2) |
| H24 | `allowCredentials(true)` removido do CORS (#7) | A API é stateless por Bearer, sem cookie; preflight sem `Access-Control-Allow-Credentials`, coberto no `FrontendUrlIT` (lote L2) |
| H25 | Índices redundantes (#10) | V9 dropa `idx_users_email`, `idx_users_slug` (cobertos pelo `UNIQUE`) e `idx_vehicles_user_id` (a listagem usa o prefixo `user_id` do índice da V7; ele é parcial, `deleted_at IS NULL`, e não atende a checagem da FK `fk_vehicle_user` num DELETE de usuário, que varre `vehicles`: custo aceito, ver #34). EXPLAIN da listagem (30 mil veículos, 3 mil do usuário) igual antes e depois: sem status, `Bitmap Index Scan` em `idx_vehicles_user_status_created` + top-N sort (~1 ms); com status, `Index Scan` + `Incremental Sort` (~0,03 ms); sem `Seq Scan` (IT `VehicleHardeningIT`). `idx_vehicles_status` ficou: não tem `user_id` na frente, e a vitrine pública pode filtrar por status sem dono. Índice `(user_id, created_at DESC) WHERE deleted_at IS NULL` não foi criado: o plano sem status já é barato (lote L3) |
| H26 | Lock timeout em `FOR UPDATE` (#28) | `LockTimeout.apply()` faz `set_config('lock_timeout', ..., true)` (equivale a `SET LOCAL`) antes do `findActiveForUpdate`: o Hibernate não aplica timeout positivo em `FOR UPDATE` no PostgreSQL, então a dica JPA não serve. `app.lock.timeout` (padrão 3 s, `LockProperties`). `PessimisticLockingFailureException`/`PessimisticLockException`/`LockTimeoutException` → 409 no `GlobalExceptionHandler`, com WARN sem a mensagem do driver; a venda da AF-023 reusa o mesmo par (lote L3) |
| H27 | Serialização uniforme do veículo (#29) | `ResponseFormat.money` (escala 2) e `.utc` aplicados nos DTOs de veículo e em `UserMeResponse.createdAt`. Escolhido normalizar no DTO e não `spring.jackson.time-zone=UTC`: essa propriedade só vale para `Date`/`Calendar` e para `java.time` sob `WRITE_DATES_WITH_CONTEXT_TIME_ZONE`, mudaria todos os endpoints de uma vez e não resolveria a escala do preço. O DTO é determinístico e local; novo DTO com dinheiro/data deve usar `ResponseFormat`. IT com JVM em `America/Manaus` compara POST/PUT/PATCH/GET/listagem (lote L3) |
| H28 | Entidades e repositórios de usuário/perfil movidos de `auth` para `user` (#12, lote L4) | `User`, `UserProfile`, `UserRepository`, `UserProfileRepository` e `AccountState` agora em `user.domain`/`user.repository`. `RefreshToken`, `PasswordResetToken` e seus repositórios ficam em `auth`: só `auth` os usa, são o domínio de sessão/recuperação de senha. O ciclo de pacotes `auth` ↔ `user` resultante está no #35 |

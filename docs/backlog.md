# Backlog técnico

Pendências, hardening e débitos técnicos da AutoFolio API que não pertencem a um card do roadmap em andamento. Origem: Action Items da [ADR-001](adr/ADR-001-padroes-obrigatorios-de-engenharia.md) e a avaliação geral do tech lead (chore de 2026-11-09).

**Prioridade:** Alta (bloqueia ou expõe risco real), Média (qualidade/robustez), Baixa (hardening ou conveniência).
**Status:** Aberto, Decidido (aprovado, ainda não implementado), Em andamento, Feito.

## Pendências abertas

### Segurança

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 3 | Rate limit no forgot-password (os limites do executor `@Async` foram feitos, H23) | Média | AF-043 / hardening, antes do go-live | Aberto |
| 4 | Rate limit nos endpoints que confirmam senha (`DELETE /users/me`, `PATCH /users/me/password`), junto com o do login | Média | Hardening, antes do go-live | Aberto |
| 8 | Endpoint de reativação de conta e anonimização LGPD | Média | Sprint 4 (clientes/LGPD) | Aberto |

### Build e qualidade

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 9c | `maven-enforcer-plugin` com Java `[21,22)` (o Maven do Homebrew roda em Java 26 e quebra o Byte Buddy). Plugin novo: depende de aprovação do dono (ADR-001 §5.5). Hoje o README e o AGENTS.md só orientam a forçar o JDK 21 | Média | Antes da AF-044 (CI) | Aberto: decisão do dono (D2) |
| 9e | `-javaagent` do `byte-buddy-agent` via `${settings.localRepository}` no surefire: validar na AF-044 (CI) com cache limpo e repositório Maven relocado. Alternativa (`maven-dependency-plugin:properties`) é plugin novo e precisa de decisão do dono (ADR-001 §5.5) | Baixa | AF-044 (CI) | Aberto |
| 9f | Migrar `FrontendProperties` e `BusinessProperties` para `@Validated` (Bean Validation), unificando o padrão com `JwtProperties` e `CloudinaryProperties` | Baixa | Limpeza de configuração | Aberto |

### Arquitetura e módulos

| # | Item | Prioridade | Sprint / card sugerido | Status |
|---|---|---|---|---|
| 13 | Storage genérico em `shared/media` (hoje `ProfilePhotoStorage` é específico do perfil) e limites multipart por endpoint | Média | AF-020 (fotos de veículo) | Aberto |
| 14 | `vehicle_photos` sem `public_id` do Cloudinary e sem `UNIQUE(vehicle_id, position)`; migration necessária para apagar a mídia e garantir a ordem | Alta | AF-020 | Aberto |
| 15 | `cashflow_category`: o enum do banco usa `SALE`, o card da AF-022 pede `VENDA`; alinhar antes de implementar | Média | AF-022 | Aberto |
| 25 | AF-022 (cashflow x veículo): o cashflow não deve vincular lançamento a veículo removido (soft delete) e exibe o vínculo como removido; o `vehicle` passa a ler despesas via serviço/projeção do cashflow (hoje `VehicleService`/`VehicleDetailDto` usam repositório e entidade do cashflow); remover `@Immutable` de `CashFlowEntry` (e de `VehiclePhoto` na AF-020); teto/paginação das despesas no detalhe do veículo | Média | AF-022 / AF-020 | Aberto |
| 26 | AF-020: fotos de veículo soft-deleted (AF-018) permanecem no Cloudinary; definir a limpeza da mídia | Média | AF-020 | Aberto |
| 27 | Extrair a validação de `page`/`size`/`sort` do `VehicleService` para um helper em `shared/web` antes da próxima listagem paginada | Baixa | Próxima listagem paginada | Aberto |
| 31 | Fluxo de PR (ADR-001 §8.7) suspenso enquanto o `gh` não estiver autenticado: por decisão do dono (2026-11-16), os lotes são commitados direto na `develop` local, com a identidade dele, sem PR e sem push. Retomar branch + PR quando o `gh auth login` for feito (e liberar commit/push dos agentes em `.claude/settings.local.json`) | Média | Assim que o dono autenticar o `gh` | Aberto |
| 32 | `deleteExpiredBatch` (refresh e reset): ordenar o lote por `expires_at` em vez de `id` (com `skip locked` a ordem por id não serve mais contra deadlock, e `expires_at` usa o índice da V8). Adiado: volume atual desprezível e mexer agora reabriria o ciclo (rev-perf/techlead, lote L2) | Baixa | Hardening | Aberto |
| 33 | Forgot-password concorrente: o `SqlExceptionHelper` do Hibernate loga WARN+ERROR de `duplicate key ... uq_password_reset_tokens_pending_user` antes do INFO tratado do `PasswordResetService` (aceito pela ADR-001 §1.8, sem PII). Ao configurar alertas, filtrar esse ERROR esperado ou evitar a violação (ex.: `INSERT ... ON CONFLICT DO NOTHING`). Obs. do QA: N pedidos simultâneos podem gerar vários e-mails, e só o último link vale | Baixa | AF-046 (monitoramento) | Aberto |
| 34 | Hard delete de usuário (se vier a existir): a FK `fk_vehicle_user` não tem índice total em `vehicles(user_id)` (o da V7 é parcial) e a checagem varre a tabela. Criar `vehicles(user_id)` total ou aceitar o seq scan | Baixa | Quando houver exclusão de conta | Aberto |
| 35 | Ciclo de pacotes `auth` ↔ `user` (criado pelo #12, H28): `auth` → `user` (entidades e repositórios) e `user` → `auth` (`UserService` usa `SessionRevoker` e `TokenService`: revogação e emissão de token na troca de senha/exclusão). Funciona e nenhuma ADR proíbe. Saída: orquestrar troca de senha/exclusão a partir de `auth`, ou uma porta em `user` implementada por `auth` (cobrindo também a emissão de token, não só a revogação) | Baixa | Hardening | Aberto |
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

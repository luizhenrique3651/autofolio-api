# AutoFolio — Roadmap revisado (cards AF-020 em diante)

> Revisão do `AutoFolio_Roadmap_Sprints.docx` (que continua sendo o **original**, em `doc/`, fora do git) para os cards AF-020 a AF-047, mais o AF-051, e dois cards novos (AF-075 e AF-076). Este arquivo é versionado em `docs/roadmap.md` (decisão do dono, antiga D6).
> Fontes: roadmap em texto (`~/.cache/egeon-autofolio/roadmap.txt`), ADR-001 a ADR-006, `docs/backlog.md` (itens `#N` e Histórico `H`). O DoD (§2.3 do original) e a convenção de commits (§2.4) foram transcritos na **seção 2A** abaixo, com a alteração do item 3 da seção 2 já aplicada; o `.docx` só é necessário para os cards até a AF-019.

**Legenda de origem** (cada mudança de critério carrega a sua): `[ADR-001 §x]`, `[ADR-003]`, `[#N]` item do backlog absorvido, `[H n]` item do Histórico, `[desvio]` diverge do card e está registrado na ADR-001, `[D n]` decisão pendente do dono no backlog, `[novo]` critério criado nesta revisão, `[revisão]` e `[revisão 3]` mudança de texto do card (a 3 é a do DoD/Swagger, item 3 da seção 2).

## 1. Estado atual

- **Feitos:** AF-009 a AF-019 (perfil, veículos CRUD/estados, soft delete) e os lotes de hardening L1–L4 do backlog (H15–H28).
- **Próximo:** Sprint 3, a partir da **AF-020**. O fluxo volta a ser `feature/AF-XXX` → PR → `develop` quando o `gh` for autenticado (#31; até lá, commits direto na `develop` local pelo maestro).
- **Base técnica já pronta que os cards devem reusar:** `ActiveAccountValidator` (H5), `ResponseFormat.money/.utc` (H27), `LockTimeout` + `findActiveForUpdate` + 409 em lock (H26), `ExpiredTokenCleaner` como modelo de job agendado (H22), executor `@Async` limitado (H23), SMTP e `PasswordResetMailer` assíncrono, `AbstractPostgresIT` com Awaitility (H16).

## 2. Resumo das mudanças transversais

| # | Mudança | Origem |
|---|---|---|
| 1 | Recurso de outro usuário responde **404** (nunca 403), em todos os cards | ADR-003 |
| 2 | Testes novos em `given_when_then`; ITs estendem `AbstractPostgresIT` (Testcontainers) | ADR-001 §6.8, H14 |
| 3 | DoD, item Swagger: `@Operation`/`@ApiResponse` em todo endpoint novo **a partir da AF-020**; a AF-035 cobre só o retroativo (AF-009..019) | revisão |
| 4 | Branch `feature/AF-XXX` a partir da `develop`, PR para a `develop`; produção é `master` (o roadmap diz `main`) | ADR-001 §8.7, desvio AF-001 |
| 5 | Dinheiro e datas nos DTOs passam por `ResponseFormat` | H27 |
| 6 | Conflito do card AF-020 (20 fotos × 10 MB por request) resolvido com lotes de até 5 por request; upload ao Cloudinary fora de transação, com outbox de reconciliação; o upload é síncrono (exceção consciente à ADR-001 §4.1, registrada na ADR de mídia) | desvio, ADR de mídia (AF-020) |
| 6b | `DELETE` de foto agora apaga a mídia (via outbox); o card dizia que não removia | desvio |
| 7 | Categoria de lançamento da venda fica `SALE` (o card pede `VENDA`) | desvio |
| 8 | Rate limit (login, forgot-password, confirmação de senha, reativação, contato) na **aplicação com Bucket4j**, num card próprio (AF-076); sai do Nginx | #3, #4, ADR-005 |
| 9 | Dependências novas aprovadas pelo dono e registradas na ADR-001 §5.5: Spring Retry (AF-020), Bucket4j (AF-076), Thymeleaf (AF-033), Commons CSV + OpenPDF (AF-037/038), `maven-enforcer-plugin` (AF-044) | ADR-001 §5.5 |
| 10 | CI é a AF-044; Nginx/TLS é a AF-043 (sem rate limit) | revisão |

Todas as decisões do dono (D1 a D7) estão resolvidas: ver ADR-005, ADR-006 e a emenda da ADR-001 §5.5.

**Absorções do backlog nesta revisão** (saem do backlog aberto para a seção "Absorvidos em cards (pendentes)" e só vão ao Histórico na entrega do card): #3, #4, #13, #14, #15, #16, #17, #18, #19, #20, #21, #22, #25, #26, #27, 9e e #33 (AF-046, fica aberto lá); #8 virou a ADR-006 (card AF-075). Mantidos abertos: #31, #32, #34, #35, 9f; 9c foi aprovado (AF-044).

## 2A. DoD e convenção de commits (transcritos do original, §2.3 e §2.4)

Estas duas seções existiam só no `.docx`. Passam a ser lidas **aqui**, já com a alteração do item 3 da seção 2 aplicada; o `.docx` fica só para os cards até a AF-019.

### Definition of Done (original §2.3, revisado)

Uma task só está pronta quando:
- Código na branch `feature/AF-XXX`, a partir da `develop`, e PR para a `develop` sem conflitos (merge pelo techlead, ADR-001 §8.7). Enquanto o `gh` não estiver autenticado (backlog #31), o maestro commita direto na `develop` local, depois do QA.
- Critérios de aceite do card verificados.
- Testes unitários da lógica de negócio (Services), cobertura ≥ 80% em linhas e branches por `*Service` (JaCoCo no `mvn verify`), nomes `given_when_then`. `[ADR-001 §6.8]`
- Nenhuma violação de lint ou formatação: `mvn checkstyle:check` com 0 violações (Google Style, 4 espaços, ADR-002); no frontend, eslint.
- **Swagger:** todo endpoint novo documentado com `@Operation` e `@ApiResponse`, **a partir da AF-020**; a AF-035 cobre só o retroativo (controllers até a AF-019). (O original exigia o Swagger em todo card.)
- Suíte oficial e `mvn verify` verdes e nada fora do escopo do card alterado (AGENTS.md §3).

### Branches e commits (original §2.4)

| Tipo | Padrão de branch | Exemplo de commit |
|---|---|---|
| Feature | `feature/AF-XXX-descricao` | `feat(AF-017): implementar listagem de veículos` |
| Fix | `fix/AF-XXX-descricao` | `fix(AF-025): reverter status do veículo em erro de venda` |
| Chore | `chore/AF-XXX-descricao` | `chore(AF-003): configurar docker-compose local` |
| Docs | `docs/AF-XXX-descricao` | `docs(AF-045): documentar o VehicleController` |
| Test | `test/AF-XXX-descricao` | `test(AF-046): testes unitários do SaleService` |
| Refactor | `refactor/AF-XXX-descricao` | `refactor(AF-020): extrair CashFlowFactory do SaleService` |

**Formato de branch vigente: ADR-001 §8.7** (`feature/AF-XXX` com sufixo opcional, `fix/<assunto>` e `chore/<assunto>` para backlog, `feature/AF-XXX-AF-YYY` para tasks encadeadas). A coluna de branch acima é a do original e vale só onde não conflitar com a ADR.

Mensagem em Conventional Commits com o id do card (ADR-001 §8.5), em português como nos commits existentes. Um commit por task (ADR-001 §8.6).

---

## Sprint 3 — Fotos de veículos + vendas

### AF-020 · STORY · CRÍTICA · 5 SP · EP-03
**POST /vehicles/:id/photos — Upload múltiplo de fotos para o Cloudinary**

Critérios revisados:
- Aceita de 1 a 5 arquivos por request (`files[]`); 0 ou mais de 5: 400. O frontend envia lotes em sequência até 20 fotos por veículo; passar de 20 no total: 409. `[desvio]` (o card pedia 20 × 10 MB numa requisição)
- Formatos JPG, JPEG, PNG e WEBP; outros: 400. 10 MB por arquivo: 413. Veículo `SOLD`: 409 (a venda fecha o histórico, como no `PUT`). Veículo soft-deleted, inexistente ou de outro usuário: 404. `[ADR-003, #26]`
- **Upload síncrono, sem I/O externo sob transação ou lock** (o cliente precisa da URL na resposta, então o upload não vai por `@Async`: exceção consciente à ADR-001 §4.1, registrada na ADR de mídia com emenda na §4.1; sem transação nem conexão de banco aberta durante o upload e com timeout explícito do Cloudinary, ADR-001 §4.2) `[ADR de mídia, ADR-001 §4.2]`: (1) valida arquivos e checa o veículo (`findByIdAndUserId`, ativo, sem lock); (2) envia ao Cloudinary **fora de transação** (pasta `vehicles/{vehicleId}/`, `width=1200`, `crop=limit`, `public_id` próprio), respeitando o teto de uploads simultâneos por usuário; (3) **transação curta**: trava o veículo (`findActiveForUpdate`, timeout e 409 de H26), revalida status e teto de 20, calcula a posição (base 1, última + 1) e insere as linhas; (4) se a etapa 2 ou 3 falhar, a própria etapa 4 remove direto do Cloudinary o que já subiu; se essa remoção falhar, grava o `media_cleanup` numa transação **nova**, depois do rollback (a transação que falhou não grava nada). `[#14, #22, H26]`
- Migration nova: `vehicle_photos.public_id` (NOT NULL), `UNIQUE(vehicle_id, position)`, `user_profiles.photo_public_id` e a tabela de reconciliação `media_cleanup`. `[#14, #21, #26]`
- **Reconciliação de mídia:** tabela outbox `media_cleanup(id, public_id, created_at, attempts, last_error)`. Toda remoção de mídia **que acompanha uma mudança de banco** (DELETE de foto, soft delete de veículo, troca de foto de perfil) grava a linha **na mesma transação** dessa mudança; o rollback de upload segue a regra da etapa 4; um job agendado no molde do `ExpiredTokenCleaner` (lotes, `skip locked`, cron em propriedade) apaga no Cloudinary e remove a linha; **falha** incrementa `attempts` e registra WARN com `public_id`, `attempts` e tipo da exceção, **sem a mensagem do provedor** no log nem em `last_error`; há **teto de `attempts`** (propriedade): ao atingi-lo, um ERROR uma única vez e a linha deixa de ser reprocessada; "not found" do Cloudinary conta como sucesso (a mídia já não existe). `[ADR-001 §1.1, §1.6, §1.7]` `VehicleService.delete` passa a gravar, na mesma transação do soft delete, o `public_id` de todas as fotos do veículo em `media_cleanup` (as fotos vêm da tabela `vehicle_photos`, que não tem `deleted_at` próprio). Teste unitário e IT do job e do delete (sucesso, falha e retry). `[#26, H22]`
- **ADR nova na AF-020 (mídia):** a decisão é transversal (storage genérico, upload fora de transação, outbox, limites, retry); escrever a ADR junto do código. Ela (a) fixa a regra "nada externo sob transação ou lock"; (b) registra o **upload síncrono como exceção consciente à ADR-001 §4.1** (que manda I/O lento por `@Async`), com emenda na §4.1 apontando para ela; (c) trata o **órfão de crash entre upload e commit** (ex.: linha "pendente" no outbox gravada antes do upload e apagada no sucesso) ou aceita o risco explicitamente. `[AGENTS.md §2]`
- **Foto de perfil** precisa de `public_id`: coluna `user_profiles.photo_public_id` (hoje só existe `photo_url`), preenchida no upload; fotos antigas sem `public_id` ficam fora da limpeza. `[#21]`
- **Storage genérico** em `shared/media` (upload, remoção por `public_id`, pasta e transformação como parâmetros); `ProfilePhotoStorage` passa a usá-lo. `[#13]`
- **Multipart:** o limite do Spring é global (`application.yml`, `spring.servlet.multipart`), então o global sobe para 10 MB por arquivo e 55 MB por request; os 5 MB da foto de perfil passam a ser validados no serviço (413 em `ProblemDetail`). Rever `server.tomcat.max-swallow-size` junto com a AF-043. `[#13, #18]`
- Retry com backoff exponencial curto no storage (`spring-retry` + `spring-aspects`, aprovados; `@EnableRetry` e `@Retryable` num bean chamado por proxy, nunca por `this`), **só** em timeout e 5xx, nunca em 4xx; esgotado: 502 (AF-014). `[#20, ADR-001 §5.5]`
- Limite de uploads simultâneos por usuário (semáforo/contador por `userId`); acima: 429 com `Retry-After`. `[#22]`
- `VehiclePhoto` **sem** `@Immutable`; builder preenche todo campo `nullable = false`. `[#25]`
- Retorna 201 com `VehiclePhotoDto { id, url, position }`. `@Operation`/`@ApiResponse`; logs sem PII (ADR-001 §1.6); testes unitários do Service (≥ 80%) e IT com Cloudinary simulado.

### AF-021 · STORY · MÉDIA · 3 SP · EP-03
**PATCH /vehicles/:id/photos/order · DELETE /vehicles/:id/photos/:photoId**

Critérios revisados:
- `PATCH /order` recebe `{ photoIds: [...] }` com **todas** as fotos do veículo, sem repetição; ID inválido, de outro veículo ou lista incompleta: 400. 200 com a lista na nova ordem. Veículo `SOLD`: 409.
- Reordenação sob o lock do veículo (`findActiveForUpdate`, H26), em duas fases (posições temporárias) para respeitar o `UNIQUE(vehicle_id, position)`. `[#14]`
- `DELETE` remove a linha, **compacta as posições** (1..n sem buraco) na mesma transação e grava o `public_id` em `media_cleanup`; o job apaga a mídia no Cloudinary. 204. Desvio: o card dizia "não remove do Cloudinary"; registrado na ADR-001 e na seção 3. `[#26, desvio]`
- Ao trocar a foto de perfil, a anterior (`photo_public_id`) entra em `media_cleanup` na mesma transação. `[#21]`
- Foto não tem `deleted_at` próprio: "foto de veículo soft-deleted" é a foto cujo veículo tem `deleted_at`; as queries de foto fazem join com veículo ativo. Veículo ou foto alheios, removidos ou inexistentes: 404. `[#26, ADR-003]`
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-022 · TASK · ALTA · 5 SP · EP-04
**Implementar CashFlowFactory**

Critérios revisados (ordem de nascimento: `Sale` e a migration nascem aqui; Client mínimo na AF-023):
- **Migration única:** `cash_flow_entries.deleted_at` (índice parcial `WHERE deleted_at IS NULL`); `sales.deleted_at`; troca do `UNIQUE` de `sales.vehicle_id` por índice único parcial `WHERE deleted_at IS NULL` (decisão da AF-024). O `UNIQUE` da V1 é **inline** na coluna, então o Postgres o nomeou `sales_vehicle_id_key`: a migration faz `DROP CONSTRAINT sales_vehicle_id_key` por esse nome. O `idx_sales_vehicle_id` (V1, não parcial) fica redundante com o parcial para as leituras de venda ativa e é **dropado na mesma migration** (veículo só sofre soft delete, então a FK não precisa dele). `[#25]`
- **Entidade `Sale` e `SaleRepository` nascem nesta AF** (a tabela existe desde a V1, a entidade não); a AF-023 acrescenta serviço e controller.
- **Filtro `deleted_at IS NULL`** em todas as queries e agregações do `CashFlowEntryRepository` (inclusive as que o `VehicleService` usa hoje); estorno e `DELETE /cashflow` fazem soft delete. A AF-024 (estorno) e a checagem da AF-040 dependem disso. `[#25]`
- **Serviço de leitura de despesas por veículo** no `cashflow`, com teto de linhas e total agregado no banco, sem expor entidade nem repositório. Nasce aqui; AF-023, AF-024 e AF-034 o consomem, e a AF-026 só migra o `VehicleService`/`VehicleDetailDto` para ele. `[#25]`
- `CashFlowFactory.fromSale(sale)`: `type=INCOME`, **`category=SALE`**, `amount=sale.finalPrice`, `entryDate=sale.saleDate`, `description="Venda: {brand} {model} ({yearFab})"`. Desvio SALE x VENDA já registrado na ADR-001. `[#15, desvio]`
- `vehicleId` só é vinculado a veículo com `deleted_at IS NULL`. `CashFlowEntry` **sem** `@Immutable`. `[#25]`
- Chamada dentro do mesmo `@Transactional` da venda; falha reverte tudo. Teste unitário com mock de `sale`.
- SP: de 2 para 5 (migration, entidade `Sale` e serviço de leitura entram aqui), decisão do techlead.

### AF-023 · STORY · CRÍTICA · 8 SP · EP-04
**POST /sales — Registrar venda com automações**

Critérios revisados:
- **Client mínimo nasce aqui** (entidade `Client` e `ClientRepository`, tabela da V1); CRUD completo, anonimização e endpoints ficam na AF-027.
- Veículo carregado com `findActiveForUpdate` (timeout e 409, H26); status diferente de FOR_SALE/RESERVED: 409. Venda duplicada do mesmo veículo é barrada pelo índice único parcial (AF-022). `[H26]`
- **Sem I/O externo na transação** (nada de Cloudinary ou SMTP sob lock); qualquer e-mail ou limpeza vai por `@Async`/outbox depois do commit. `[ADR-001 §4.1 (I/O fora da requisição)]`
- `clientId` de outro usuário ou inexistente: 404. `[ADR-003]`
- Demais critérios do card mantidos (201 com `SaleDetailDto` e lucro, cliente automático por nome+whatsapp, INCOME via factory no mesmo `@Transactional`, veículo → SOLD).
- Lucro = `finalPrice` − despesas lidas pelo serviço do cashflow (AF-022). `[#25]`
- Valores e datas do DTO por `ResponseFormat`. `[H27]`
- `@Operation`/`@ApiResponse`; `given_when_then`, com IT de rollback.

### AF-024 · STORY · ALTA · 3 SP · EP-04
**GET /sales · GET /sales/:id · GET /sales/summary · DELETE /sales/:id**

Critérios revisados:
- **Estorno = soft delete da venda** (`sales.deleted_at`): o índice único parcial `WHERE deleted_at IS NULL` (AF-022) permite vender o mesmo veículo de novo e preserva o histórico da venda estornada. Descartado: hard delete (perde histórico e vínculo do lançamento), que também seria o caminho se o `UNIQUE(vehicle_id)` da V1 fosse mantido. `[#25]`
- `DELETE /sales/:id`, no mesmo `@Transactional`: trava o veículo (`findActiveForUpdate`), volta a FOR_SALE, marca `deleted_at` na venda e no INCOME; sem I/O externo. Venda já estornada: 404.
- `GET /sales`, `/sales/:id` e `/summary` só leem vendas com `deleted_at IS NULL`.
- Helper de validação de `page`/`size`/`sort` extraído do `VehicleService` para `shared/web`. `[#27]`
- Despesas do detalhe vêm do serviço do cashflow (AF-022), com teto. `[#25]`
- Venda de outro usuário: **404** (o card dizia 403). `[ADR-003]`
- `@Operation`/`@ApiResponse`; `given_when_then`.

## Sprint 4 — Fluxo de caixa + clientes

### AF-025 · STORY · CRÍTICA · 5 SP · EP-04
**CRUD de fluxo de caixa — /cashflow**

Critérios revisados:
- Endpoints e filtros do card mantidos; `category` usa o enum do banco (`SALE` etc.). `[#15]`
- `vehicleId` informado deve ser de veículo ativo do usuário (inexistente, alheio ou removido: 404). `[#25, ADR-003]`
- Lançamento ligado a veículo depois removido exibe o vínculo como "removido" no detalhe, sem quebrar. `[#25]`
- `CashFlowEntry` sem `@Immutable`; `DELETE` é soft delete (`deleted_at`, AF-022) e as listagens filtram `deleted_at IS NULL`. `[#25]`
- Isolamento por usuário com 404 (nunca 403). `[ADR-003]`
- Helper de paginação de `shared/web`. `[#27]`
- Valores por `ResponseFormat`. `[H27]`
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-026 · STORY · ALTA · 3 SP · EP-04
**GET /cashflow/balance · GET /cashflow/vehicle/:vehicleId**

Critérios revisados:
- Critérios do card mantidos (período padrão: mês corrente); somas só com `deleted_at IS NULL`. `[#25]`
- **Migra o `VehicleService`/`VehicleDetailDto`** para o serviço de leitura de despesas criado na AF-022 (hoje usam repositório e entidade do cashflow), com teto ou paginação. O serviço em si não nasce aqui. `[#25]`
- `GET /cashflow/vehicle/:id` com veículo alheio ou inexistente: 404. `[ADR-003]`
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-027 · STORY · ALTA · 5 SP · EP-05
**CRUD de clientes — /clients com LGPD**

Critérios revisados:
- Critérios do card mantidos (consentimento, anonimização por `DELETE`, vendas preservadas).
- Cliente de outro usuário: 404. `[ADR-003]`
- Helper de paginação de `shared/web`. `[#27]`
- A anonimização/reativação do **vendedor** (conta) não é deste card: ADR-006, card AF-075. `ADR-006`
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-076 · STORY · ALTA · 5 SP · EP-02
**Rate limit na aplicação com Bucket4j**

Descrição: implementa o mecanismo da ADR-005 e o aplica aos endpoints existentes. É o primeiro card que o exige (a AF-032 depende dele); deve entrar antes do go-live. Cumpre #3 e #4 do backlog. `[ADR-005, #3, #4]`

Critérios de aceite:
- Dependência `com.bucket4j:bucket4j-core` (aprovada, ADR-001 §5.5; versão estável compatível com Java 21 fixada aqui).
- Filtro/interceptor em `shared/` com política por endpoint; chave = `userId` do JWT quando autenticado, IP no anônimo. Valores em `app.rate-limit.*` (um só lugar, ADR-001 §5.3): login, forgot-password e reativação por IP; `DELETE /users/me` e `PATCH /users/me/password` por usuário; `contact` (AF-032) 5 por hora por IP. `ADR-005`
- Mapa de buckets com teto de chaves e expiração por inatividade (varredura agendada no molde do `ExpiredTokenCleaner`), sem dependência extra; no teto, bucket global compartilhado. `[ADR-005, ADR-001 §4]`
- IP real: `server.forward-headers-strategy=native` e `server.tomcat.remoteip.internal-proxies` restrito ao Nginx; o Nginx sobrescreve `X-Forwarded-For` com `$remote_addr` (AF-043). Teste: `X-Forwarded-For` enviado pelo cliente não altera a chave. `[ADR-005, ADR-001 §3]`
- O filtro roda **depois do `RequestIdFilter`** e escreve ele mesmo a resposta (o `GlobalExceptionHandler` não alcança exceção de filtro): 429 em `application/problem+json` com `requestId` e `timestamp` e `Retry-After` em segundos (ADR-001 §1.5, §2); coberto por IT. `[ADR-005]`
- Log: **um** WARN por chave mascarada e política por janela (hash truncado com sal, sem IP nem e-mail) e contagem periódica de bloqueios em INFO; ao entrar no bucket global do teto, ERROR uma vez, e INFO ao sair. Nunca um WARN por requisição bloqueada. `[ADR-001 §1.1, §1.6, ADR-005]`
- Login com **segundo bucket por conta** (hash do e-mail com sal) além do bucket por IP; valores em `app.rate-limit.*`. `[ADR-005]`
- Variáveis novas no `.env.example` sem valores reais, com mapeamento explícito no yml. `[ADR-001 §5.2, §5.4]`
- `@ApiResponse` 429 nos endpoints cobertos; testes unitários e IT de 429 por política (`given_when_then`).

### AF-075 · STORY · ALTA · 5 SP · EP-02
**Desativação reativável e anonimização da conta do vendedor (LGPD)**

Descrição: completa o `DELETE /users/me` com reativação por 30 dias e anonimização por job, conforme a ADR-006. Depende da AF-020 (`media_cleanup`), da AF-027 (anonimização de clientes) e da AF-076 (rate limit da reativação, que vem antes neste sprint). Liga as AF-030/031 (portfólio de conta inativa responde 404). `[ADR-006, ex-#8]`

Critérios de aceite:
- Migration: `users.deactivated_at` e `users.anonymized_at` (nullable). `DELETE /users/me` grava `deactivated_at`, desativa a conta e revoga os refresh tokens. `[ADR-006, ADR-001 §5.6]`
- `POST /auth/reactivate` (e-mail e senha) dentro de `app.account.reactivation-days` (padrão 30, mapeado no yml) e com a conta desativada e não anonimizada: zera `deactivated_at`, `active=true`, responde com tokens novos. **Toda falha devolve o mesmo 401 genérico** (credencial errada, fora do prazo, anonimizada, e-mail inexistente, conta já ativa), sem 404, para não enumerar contas. Política de rate limit da AF-076. `[ADR-006, ADR-005, ADR-001 §3]`
- Login comum de conta desativada segue recusado com 401 genérico (não revela o estado). `[ADR-001 §3]`
- Job agendado de anonimização (molde do `ExpiredTokenCleaner`: lotes, `skip locked`, cron em propriedade), uma transação por conta: nome, e-mail (domínio reservado `.invalid`) e slug viram valores não identificáveis e únicos; perfil limpo (bio, telefone, cidade, especialidades, `photo_url`); senha invalidada; tokens apagados; `anonymized_at` gravado; `public_id` da foto de perfil **e de todas as fotos dos veículos** em `media_cleanup` e linhas de `vehicle_photos` removidas. `[ADR-006, AF-020]`
- **PII de terceiros na mesma transação:** anonimiza os `clients` do vendedor (rotina da AF-027, por isso depende da AF-027) e apaga os `portfolio_leads` (tabela da AF-032, que já nasce com essa regra; se o job vier antes, a limpeza é ativada com a AF-032). Veículos, vendas e lançamentos permanecem sem dado pessoal. `[ADR-006, ADR-001 §1.6]`
- Falha numa conta: ERROR com `userId` e tipo da exceção (stacktrace uma vez, ADR-001 §1.8), segue para a próxima; cada lote termina com INFO de contagem (anonimizadas e falhas). Teste do caminho de falha. `[ADR-001 §1.1, §1.8]`
- Portfólio (AF-030/031) responde 404 para conta desativada ou anonimizada. `ADR-006`
- Logs só com `userId` e contagens, sem e-mail, nome ou slug (ADR-001 §1.6).
- `@Operation`/`@ApiResponse`; testes `given_when_then` (prazo, janela, anonimização, idempotência do job) com IT em `AbstractPostgresIT`.

### AF-028 · TASK · ALTA · 3 SP · EP-04
**Testes unitários — SaleService e CashFlowService**

Critérios revisados:
- Nomes de teste `given_when_then` (o card dizia `shouldDoX_whenY`). `[ADR-001 §6.8, H14]`
- Mocks dos repositórios, serviço montado por `serviceAt(Clock)` quando houver data. Cobertura ≥ 80% (linhas e branches) validada pelo `mvn verify` (JaCoCo, H8).
- Cobrir também: estorno, rollback, lock timeout → 409, veículo/cliente alheio → 404.

### AF-029 · TASK · MÉDIA · 4 SP · EP-04
**Testes de integração — fluxo completo de venda**

Critérios revisados:
- IT estende `AbstractPostgresIT` (Testcontainers com a imagem oficial já configurada) em vez de montar `@Testcontainers` próprio; roda no `mvn verify` e na suíte oficial. `[ADR-001 §6, H15]`
- Nomes `given_when_then`. `[ADR-001 §6.8]`
- Demais critérios mantidos (fluxo completo, estorno → FOR_SALE e INCOME revogado, sem dados pré-existentes, < 60 s).
- Incluir: venda concorrente do mesmo veículo (um 201, um 409). `[H26]`

## Sprint 5 — Portfólio público + dashboard

### AF-030 · STORY · ALTA · 3 SP · EP-05
**GET /portfolio/:slug**

Critérios revisados:
- 404 se o slug não existir **ou a conta não estiver `active=true`** (inclui conta desativada e anonimizada, ADR-006). `[#16, H5, ADR-006]`
- `totalSold` e `topBrands` leem só vendas com `deleted_at IS NULL` (estornadas fora, AF-024); `totalActiveListings` e `topBrands` ignoram veículos com `deleted_at`. `[AF-024, novo]`
- Demais critérios mantidos (cache `public, max-age=300`, sem dados internos).
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-031 · STORY · ALTA · 3 SP · EP-05
**GET /portfolio/:slug/vehicles · …/:vehicleId · …/history**

Critérios revisados:
- Os 3 endpoints respondem 404 para slug inexistente **ou conta inativa/anonimizada** (`active=true`, ADR-006). `[#16, ADR-006]`
- Filtram `deleted_at IS NULL` (veículos; o `/history` só lê vendas com `deleted_at IS NULL`, AF-024); fotos pela ordem de `position`.
- Demais critérios mantidos (sem custo, margem ou comprador; histórico paginado com o helper de `shared/web`). `[#27]`
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-032 · STORY · MÉDIA · 3 SP · EP-05
**POST /portfolio/:slug/contact**

Critérios revisados:
- Rate limit de **5 contatos por hora por IP**, aplicando a política `contact` do mecanismo da AF-076 (Bucket4j na aplicação), com 429 em `problem+json` e `Retry-After`. O IP vem de `X-Forwarded-For` já sobrescrito pelo Nginx (AF-043). Depende da AF-076. `[#3, ADR-005]`
- **A API não loga o IP do contato** (IP é dado pessoal, ADR-001 §1.1/§1.6): o log do lead leva só ids de lead e vendedor; o bloqueio do rate limit loga a chave mascarada (hash truncado com sal), nunca o IP cru. `[ADR-001 §1.1, §1.6, ADR-005]`
- Slug inativo: 404. `[#16]`
- 202 independente do e-mail (envio `@Async`, executor limitado com descarte e WARN). `[H23]`
- Demais critérios mantidos (`portfolio_leads`, e-mail ao vendedor).
- O job de anonimização da AF-075 passa a apagar os `portfolio_leads` do vendedor anonimizado (ativar a limpeza e testar no IT do job). `[ADR-006]`

### AF-033 · TASK · MÉDIA · 2 SP · EP-05
**Templates de e-mail HTML**

Critérios revisados:
- Escopo reduzido a **templates**: SMTP, `JavaMailSender` e `@Async` já existem. `[revisão]`
- Templates `email-reset-password.html` e `email-new-lead.html` com Thymeleaf (`spring-boot-starter-thymeleaf`, **aprovado pelo dono**, ADR-001 §5.5); o `PasswordResetMailer` passa a renderizá-los. `[ADR-001 §5.5]`
- Variáveis `MAIL_*` conferidas no `.env.example`; nenhuma variável nova sem mapeamento explícito no yml. `[ADR-001 §5.2]`
- Escapar HTML dos dados do lead (nome, mensagem). `[novo]`

### AF-034 · STORY · CRÍTICA · 5 SP · EP-06
**GET /dashboard/kpis · GET /dashboard/chart/monthly**

Critérios revisados:
- Critérios do card mantidos; cálculos usam só vendas e lançamentos com `deleted_at IS NULL` (estornadas fora, AF-024) e ignoram veículos soft-deleted onde couber. `[AF-024, novo]`
- Despesas lidas do serviço do cashflow. `[#25]`
- Valores por `ResponseFormat`; `Cache-Control` privado (`private, max-age=600`), pois a resposta é por usuário autenticado. `[novo]`
- `@Operation`/`@ApiResponse`; `given_when_then`.

### AF-035 · TASK · MÉDIA · 5 SP · EP-06
**SpringDoc OpenAPI e documentação dos controllers**

Critérios revisados:
- Escopo: **anotação retroativa** dos controllers anteriores à AF-020 (auth, user, vehicle) e `@Schema` nos DTOs; controllers novos já nascem anotados pelo DoD. `[revisão 3]`
- `@ApiResponse` documenta 404 (não 403) para recurso alheio. `[ADR-003]`
- Demais critérios mantidos (`BearerAuth`, Swagger UI com Authorize). Se a Swagger UI ficará exposta em produção é decisão a levar ao dono antes da AF-043. `[novo]`

## Sprint 6 — Relatórios, testes, qualidade

### AF-036 · STORY · ALTA · 5 SP · EP-06
**GET /reports/sales · GET /reports/cashflow**

Critérios revisados:
- Critérios do card mantidos; agregação no banco (sem carregar listas), período limitado a um teto razoável. `[ADR-001 §4]`
- Valores por `ResponseFormat`; helper de `shared/web` para parâmetros. `[H27, #27]`
- `@Operation`/`@ApiResponse` desde o início. `[revisão 3]`

### AF-037 · STORY · ALTA · 5 SP · EP-06
**GET /reports/*/export — CSV e PDF**

Critérios revisados:
- Critérios do card mantidos. Bibliotecas **aprovadas pelo dono** (ADR-001 §5.5): **Apache Commons CSV** para o CSV (no lugar do OpenCSV/CSV manual) e **OpenPDF** para o PDF; iText 7+ fica descartado (AGPL). `[ADR-001 §5.5]`
- Nome do arquivo sem PII e sem entrada do usuário sem sanitizar (cabeçalho `Content-Disposition`); proteção contra injeção de fórmula no CSV (prefixar `=`, `+`, `-`, `@`). `[novo, ADR-001 §3]`
- Geração em streaming para não estourar memória.

### AF-038 · TASK · ALTA · 3 SP · EP-06
**Strategy Pattern de exportação**

Critérios revisados: mantidos; `CsvExporter` sobre o Commons CSV e `PdfExporter` sobre o OpenPDF (aprovados, ADR-001 §5.5); testes em `given_when_then`. `[ADR-001 §5.5, §6.8]`

### AF-039 · TASK · ALTA · 4 SP · EP-01
**Coleção Postman**

Critérios revisados:
- Casos de erro de recurso alheio esperam **404** (não 403). `[ADR-003]`
- Variáveis `{{baseUrl}}` (dev e prod) e `{{token}}` mantidas; **nunca** commitar tokens ou senhas reais na coleção. `[ADR-001 §3]`
- Cobre também refresh, troca de senha e o 409 de lock/status. `[H20, H26]`

### AF-040 · TASK · ALTA · 5 SP · EP-01
**Revisão geral de segurança e qualidade**

Critérios revisados:
- 401 sem JWT em todo endpoint privado; dados de outro usuário **respondem 404**, testado com 2 usuários. `[ADR-003]`
- Confirmar `deleted_at IS NULL` em **todas** as queries de veículo, **venda** e **cashflow** (colunas da migration da AF-022, incluindo dashboard e relatórios) e que as queries de **foto** só alcançam fotos de veículo ativo (join com o veículo; foto não tem `deleted_at` próprio). `[#25, #26]`
- Confirmar o rate limit da AF-076 (Bucket4j): testes de 429 em login, forgot-password, reativação, `DELETE /users/me`, `PATCH /users/me/password` e contato do portfólio, e a configuração de IP real (`forward-headers-strategy`, `internal-proxies` e o Nginx sobrescrevendo `X-Forwarded-For` com `$remote_addr`, sem append). `[#3, #4, ADR-005]`
- Campos sensíveis fora de DTOs públicos (hash de senha, custo, margem, comprador); portfólio só `active=true`. `[#16]`
- `mvn verify` sem falha de checkstyle, teste ou cobertura.

## Sprint 7 — DevOps

### AF-041 · TASK · CRÍTICA · 3 SP · EP-01
**Provisionar VPS e acesso seguro**

Critérios revisados: mantidos. A parte que exige acesso externo (VPS, DNS, secrets) é executada pelo dono; o dev entrega o passo a passo e os arquivos. Branch de deploy: `master`. `[desvio AF-001]`

### AF-042 · TASK · CRÍTICA · 4 SP · EP-01
**Docker Compose de produção**

Critérios revisados:
- Critérios do card mantidos.
- `/actuator/health` liberado sem autenticação, **só o `health`** e sem `details` (nenhum outro endpoint do actuator exposto), para o monitoramento externo da AF-046. `[#17, ADR-001 §3]`
- Healthcheck do container da API apontando para o mesmo endpoint.
- **A porta da API não é publicada no host**: `expose` só na rede interna do compose; o único caminho de fora é o Nginx. `[ADR-001 §3]`
- `.env` do servidor nunca commitado; novas variáveis documentadas no `.env.example` sem valores reais. `[ADR-001 §5]`

### AF-043 · TASK · CRÍTICA · 3 SP · EP-01
**Nginx + Let's Encrypt**

Critérios revisados:
- Critérios do card mantidos (HTTPS, proxy `/api/*`, SPA, certbot, headers de segurança).
- `client_max_body_size` por `location`: ~6 MB nas rotas gerais e o valor do lote de fotos (≥ 5 × 10 MB mais folga) apenas em `/api/v1/vehicles/*/photos`; evita que o `max-swallow-size` de 10 MB do Tomcat drene requisição anônima grande. `[#18, AF-020]`
- **IP real e headers de proxy:** `server.forward-headers-strategy=native` no Spring, para `Location`, URLs geradas e o IP do rate limit usarem host, scheme e IP públicos atrás do TLS, **confiando só no proxy** (`server.tomcat.remoteip.internal-proxies` restrito ao endereço/rede do Nginx no compose). O Nginx **sobrescreve** `X-Forwarded-For` com `$remote_addr` (`proxy_set_header X-Forwarded-For $remote_addr;`, sem `$proxy_add_x_forwarded_for`) e também `X-Forwarded-Proto/Host`, sem repassar o do cliente; sem isso o header é falsificável e o rate limit da AF-076 é contornável. O rate limit em si **não é do Nginx**. `[#19, ADR-001 §3, ADR-005]`

### AF-044 · TASK · CRÍTICA · 5 SP · EP-01
**Pipeline CI/CD com GitHub Actions**

Critérios revisados:
- `ci.yml`: `pull_request` e `push` em `develop` e `master`; steps: checkout → JDK 21 (Zulu/Temurin) → `mvn verify` com Testcontainers (Docker do runner), cache do Maven. Falha em qualquer teste, checkstyle ou cobertura. `[ADR-001 §8.7, H15]`
- `deploy.yml`: dispara em push para **`master`** (o card dizia `main`); **só roda com o CI verde** (job de deploy com `needs: ci`, ou `workflow_run` com `conclusion == success`); build da imagem → GHCR → SSH no VPS → `docker compose pull` → `up -d`. `[desvio AF-001]`
- Validar o `-javaagent` do `byte-buddy-agent` (via `${settings.localRepository}`) com cache limpo e repositório Maven relocado; se falhar, tratar a alternativa como decisão do dono. `[#9e, ADR-001 §5.5]`
- `maven-enforcer-plugin` com Java `[21,22)` **aprovado pelo dono**, entra neste card (falha rápida no Java 26 do Homebrew); atualizar README/AGENTS.md. `[ADR-001 §5.5, ex-9c]`
- Secrets e zero-downtime conforme o card; badge do CI no README.

### AF-045 · TASK · ALTA · 3 SP · EP-01
**Backup automático**

Critérios revisados: mantidos (restore testado antes do "pronto"). Credenciais só em variáveis de ambiente; o dump nunca passa por log.

### AF-046 · TASK · MÉDIA · 1 SP · EP-01
**UptimeRobot**

Critérios revisados:
- Monitor aponta para `/actuator/health` público da AF-042 (conferir o prefixo real, com ou sem `/api/v1`). `[#17]`
- Ao configurar alertas de log, filtrar o ERROR esperado de `uq_password_reset_tokens_pending_user` ou evitar a violação. `[#33]`

### AF-047 · TASK · CRÍTICA · 2 SP · EP-01
**Smoke test de produção**

Critérios revisados:
- Critérios do card mantidos; acrescentar: 404 para recurso alheio, 429 em `problem+json` com `Retry-After` do rate limit da aplicação (ADR-005, com o IP real atrás do Nginx e `X-Forwarded-For` forjado ignorado), upload em lote de 5 fotos via Nginx (sem 413 indevido), `/actuator/health` sem credencial. `[ADR-003, ADR-005, #18, #17]`

## Sprint 8 — Frontend (único card revisado)

### AF-051 · TASK · CRÍTICA · 3 SP · EP-07
**Axios + interceptors JWT**

Critérios revisados:
- Tokens trafegam por `Authorization: Bearer`, **sem cookie e sem `withCredentials`**; o CORS da API não envia `Allow-Credentials`. `[H24]`
- Upload de fotos em lotes de até 5 arquivos por request, enviados em sequência (não em paralelo), e tratamento de 413, 429 e 502. `[AF-020]`
- Demais critérios mantidos (injeção do header, refresh em 401 com fila, logout se o refresh falhar). O refresh token nunca é logado; no servidor só existe o hash. `[H19, ADR-001 §3.4]`

---

## 3. Desvios desta revisão (já registrados na ADR-001)

| Card | Roadmap diz | Revisado | Motivo |
|---|---|---|---|
| AF-020 | Até 20 fotos de 10 MB numa requisição | Lotes de até 5 por request, frontend em sequência | Limite de memória e de corpo no Tomcat/Nginx; falha parcial fica contida |
| AF-021 | `DELETE` não remove do Cloudinary (limpeza futura) | Remove a mídia por outbox (`media_cleanup`) | A mídia órfã acumularia no Cloudinary (#26) |
| AF-022 | `category=VENDA` | `SALE` | Enum já existente no banco; renomear é migration sem ganho |
| AF-018..027, AF-039/040 | 403 para recurso alheio | 404 | ADR-003 |
| AF-044 | Deploy em push para `main` | `master` | Desvio da AF-001 |

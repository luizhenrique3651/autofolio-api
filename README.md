# AutoFolio API

Backend do **AutoFolio**, sistema para vendedores autônomos de veículos gerenciarem estoque, vendas, fluxo de caixa e clientes, com um **portfólio público** acessível por URL (`/{slug}`).

API REST stateless em **Java 21 + Spring Boot 3.3**, com PostgreSQL, Flyway, autenticação JWT e upload de mídia no Cloudinary.

> **Status:** Fase 1 (MVP) em desenvolvimento. Sprints 0 e 1 (fundação e autenticação) concluídas; Sprint 2 (perfil e veículos) em andamento. Veja o [roadmap](#-roadmap).

---

## Sumário

- [Stack](#-stack)
- [Arquitetura](#-arquitetura)
- [Endpoints](#-endpoints)
- [Contrato de erros e rastreabilidade](#-contrato-de-erros-e-rastreabilidade)
- [Segurança](#-segurança)
- [Banco de dados](#-banco-de-dados)
- [Como executar localmente](#-como-executar-localmente)
- [Variáveis de ambiente](#-variáveis-de-ambiente)
- [Testes](#-testes)
- [Padrões de desenvolvimento](#-padrões-de-desenvolvimento)
- [Roadmap](#-roadmap)

---

## 🧰 Stack

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 21 (Virtual Threads habilitadas) |
| Framework | Spring Boot 3.3 (Web, Data JPA, Validation, Security, Mail, Actuator) |
| Autenticação | Spring Security 6 + OAuth2 Resource Server (JWT HS256, Nimbus) |
| Banco de dados | PostgreSQL 16 |
| Migrações | Flyway |
| Mídia | Cloudinary (SDK `cloudinary-http44`) |
| Documentação | springdoc-openapi (Swagger UI) |
| Testes | JUnit 5, Mockito, AssertJ, MockMvc, Testcontainers |
| Infra local | Docker Compose (PostgreSQL + pgAdmin) |

---

## 🏗️ Arquitetura

Organização **por domínio** (feature-based packaging), com camadas **Controller → Service → Repository** dentro de cada domínio.

```
com.autofolio
├── auth          Cadastro, login, tokens de sessão (refresh) e de recuperação de senha, redefinição de senha
│   └── security     ActiveAccountValidator (conta ativa no JwtDecoder)
├── user          Conta e perfil do usuário: entidades User/UserProfile e repositórios (/users/me, /profile)
├── vehicle       Veículos e fotos                     (Sprint 2–3)
├── sale          Vendas e estorno                     (Sprint 3)
├── cashflow      Fluxo de caixa                       (Sprint 4)
├── client        Clientes e LGPD                      (Sprint 4)
├── portfolio     Portfólio público                    (Sprint 5)
├── dashboard     KPIs e gráficos                      (Sprint 5)
├── report        Relatórios CSV/PDF                   (Sprint 6)
├── config        Security, JWT, Clock, Async, Cloudinary, PasswordEncoder, OpenApiConfig,
│                 BusinessProperties (fuso do negócio), FrontendProperties (URL do front)
└── shared
    ├── exception    GlobalExceptionHandler + factory ProblemDetails (RFC 7807)
    ├── security     CurrentUser (userId do JWT), TokenHasher (SHA-256)
    ├── validation   @StrongPassword, @Slug, ImageValidator (PNG/JPEG pelo conteúdo)
    └── web          RequestIdFilter (X-Request-Id / MDC)
```

Convenções adotadas:

- **DTOs como Java Records**, validados com Jakarta Bean Validation.
- **Erros no formato `ProblemDetail`** (RFC 7807), centralizados no `GlobalExceptionHandler`.
- **Toda mudança de schema** é uma migration Flyway nova; migrations aplicadas nunca são editadas.
- **I/O lento fora da requisição**: envio de e-mail roda em `@Async` sobre virtual threads, sem transação aberta.
- **`Clock` injetável** para regras dependentes de tempo (expiração de tokens), o que torna os testes determinísticos.

---

## 🔌 Endpoints

Base: `/api/v1`. A documentação interativa fica em **`/swagger-ui.html`** (spec em `/api-docs`).

### Autenticação (`/api/v1/auth`, pública)

| Método | Rota | Descrição | Respostas |
|---|---|---|---|
| `POST` | `/register` | Cadastra vendedor (nome, e-mail, slug, senha); devolve `{ accessToken, refreshToken, user }` | `201`, `400`, `409` |
| `POST` | `/login` | Autentica por e-mail e senha | `200`, `400`, `401` |
| `POST` | `/refresh` | Gera novo access token a partir do refresh token | `200`, `400`, `401` |
| `POST` | `/forgot-password` | Envia e-mail com link de redefinição | `202` (sempre) |
| `POST` | `/reset-password` | Redefine a senha com o token recebido por e-mail | `200`, `400` |

Exemplo de login (resposta com `expiresIn`, ao contrário do register):

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"vendedor@exemplo.com","password":"Senha123"}'
```

```json
{ "accessToken": "eyJ...", "refreshToken": "1f0c...", "expiresIn": 3600 }
```

As rotas privadas exigem `Authorization: Bearer <accessToken>`.

### Usuário (`/api/v1/users/me`, autenticada)

| Método | Rota | Descrição | Respostas |
|---|---|---|---|
| `GET` | `/api/v1/users/me` | Dados do usuário autenticado e do perfil | `200`, `401` |
| `PATCH` | `/api/v1/users/me/slug` | Altera o slug do portfólio; devolve o slug e um novo access token (o slug é claim do JWT) | `200`, `400`, `401`, `409` |
| `PATCH` | `/api/v1/users/me/password` | Altera a senha (exige a senha atual; `401` também significa senha atual incorreta) e revoga os refresh tokens. **O access token usado na chamada passa a responder `401`** (ADR-004): o cliente deve refazer o login com a nova senha | `204`, `400`, `401` |
| `DELETE` | `/api/v1/users/me` | Desativa a conta (soft delete; exige a senha; `401` também significa senha incorreta) e revoga os refresh tokens | `204`, `400`, `401` |

### Perfil (`/api/v1/profile`, autenticada)

| Método | Rota | Descrição | Respostas |
|---|---|---|---|
| `PUT` | `/api/v1/profile` | Substitui os dados editáveis do perfil (bio, WhatsApp, cidade, especialidades, anos de experiência) | `200`, `400`, `401` |
| `POST` | `/api/v1/profile/photo` | Envia a foto (`multipart/form-data`, campo `file`; PNG ou JPEG, até 5 MB) ao Cloudinary e devolve o perfil com `photoUrl` | `200`, `400`, `401`, `413`, `502` |

### Veículos (`/api/v1/vehicles`, autenticada)

| Método | Rota | Descrição | Respostas |
|---|---|---|---|
| `POST` | `/api/v1/vehicles` | Cadastra veículo do usuário do JWT, sempre com `status: DRAFT` (um `status` no corpo é ignorado); devolve o veículo completo | `201`, `400`, `401` |
| `GET` | `/api/v1/vehicles` | Lista paginada dos veículos ativos do usuário do JWT (nunca de outro dono; excluídos por soft delete ficam de fora), sem descrição nem dados de custo | `200`, `400`, `401` |
| `GET` | `/api/v1/vehicles/{id}` | Detalhe do veículo do usuário: especificações, fotos por `position`, despesas (lançamentos `EXPENSE` do caixa) e `totalCost` (soma no banco). Veículo de outro dono ou removido: `404` (ADR-003) | `200`, `400`, `401`, `404` |
| `PUT` | `/api/v1/vehicles/{id}` | Substitui todos os campos editáveis (mesmas regras do cadastro; não altera o status); a linha fica travada durante a edição (se outra operação a segura por mais de `app.lock.timeout`, 3 s, `409`); veículo `SOLD` não é editável (`409`) | `200`, `400`, `401`, `404`, `409` |
| `PATCH` | `/api/v1/vehicles/{id}/status` | Corpo `{ "status": ... }`. Só `DRAFT→FOR_SALE`, `FOR_SALE→RESERVED` e `RESERVED→FOR_SALE`; qualquer outra (inclusive `SOLD`, só pelo endpoint de venda) é `409`. UPDATE condicional: corrida também dá `409` | `200`, `400`, `401`, `404`, `409` |
| `DELETE` | `/api/v1/vehicles/{id}` | Soft delete (`deleted_at = now()`), só de veículo em `DRAFT`; outro status é `409` | `204`, `401`, `404`, `409` |

**Listagem:** filtros opcionais `status` (`DRAFT`, `FOR_SALE`, `RESERVED`, `SOLD`), `brand` (igual, sem diferenciar maiúsculas), `minPrice` e `maxPrice` (sobre `askingPrice`, inclusivos). Paginação `page` (padrão 0) e `size` (padrão 12, de 1 a 50). Ordenação `sort=createdAt,desc` (padrão), `askingPrice` ou `km`, com `,asc` ou `,desc` (sem direção, asc); qualquer outro campo é `400`. Resposta `PageResponse`: `content[]`, `page`, `size`, `totalElements`, `totalPages`. Parâmetro inválido (`sort` fora da lista, `size` > 50, `status` desconhecido, `minPrice` > `maxPrice`) responde `400` com `errors`.

**Formato das respostas:** `askingPrice` sempre com 2 casas (`95000.00`) e `createdAt`/`updatedAt` em UTC (`...Z`), iguais em POST, PUT, PATCH, GET e listagem (`ResponseFormat`).

Cadastro, obrigatórios: `brand`, `model`, `yearFab` (1900 até o ano atual), `yearMod` (igual a `yearFab` ou o seguinte), `km` (≥ 0), `color`, `engine`, `transmission` (`MANUAL`, `AUTOMATIC`, `CVT`), `fuel` (`GASOLINE`, `ETHANOL`, `FLEX`, `DIESEL`, `ELECTRIC`, `HYBRID`, `CNG`), `condition` (`EXCELLENT`, `GOOD`, `REGULAR`) e `askingPrice` (> 0, até 2 casas). Opcional: `description`.

### Monitoramento

| Rota | Observação |
|---|---|
| `/actuator/health`, `/actuator/info`, `/actuator/metrics` | Expostos, mas exigem autenticação por enquanto |

---

## 🧾 Contrato de erros e rastreabilidade

Todo erro responde `application/problem+json`:

```json
{
  "type": "https://autofolio.com/errors/unauthorized",
  "title": "Não Autorizado",
  "status": 401,
  "detail": "Credenciais inválidas.",
  "error": "Unauthorized",
  "path": "/api/v1/auth/login",
  "timestamp": "2026-10-31T12:00:00Z",
  "requestId": "3b1f6c2e-..."
}
```

- `error` é o reason phrase HTTP e `path` a URI da requisição (também no 401 do resource server).
- 400 de validação traz `errors`, lista de `{ "field": "email", "message": "..." }` (corpo, parâmetros e `ConstraintViolation`).
- 404 (`EntityNotFoundException`: inexistente ou de outro usuário, [ADR-003](docs/adr/ADR-003-404-para-recurso-de-outro-usuario.md)), 409 (`DataConflictException`, `DataIntegrityViolationException` e espera por lock além de `app.lock.timeout`, sempre genérico: sem constraint nem SQL), 500 (`"Erro interno — tente novamente."`) e 503 (banco indisponível ao validar a conta na autenticação). Enum inválido no corpo dá 400 com `errors` indicando o campo e os valores aceitos.
- O `detail` dos erros do Spring (parte ausente, tipo não suportado...) vem em português de `messages.properties`.
- 404, 405, 406 e 415 seguem o mesmo formato, com `title` em português.
- **`X-Request-Id`**: toda resposta devolve o header. O cliente pode enviar o próprio id (`[A-Za-z0-9._-]{1,64}`); caso contrário, a API gera um UUID. O mesmo id aparece no corpo dos erros (`requestId`) e em **todas as linhas de log** (`%X{requestId}`), inclusive nas tarefas `@Async`. Ao reportar um problema, informe esse id. O CORS libera o envio e a leitura do header pelo navegador (`allowedHeaders`/`exposedHeaders`).

---

## 🔐 Segurança

- **JWT de acesso** HS256, validade de **1 hora**, claims `sub` (userId), `slug`, `iat` e `exp`.
- **Refresh token** opaco (UUID), validade de **30 dias**, persistido em `refresh_tokens` apenas como **hash SHA-256** (`token_hash`; o valor cru só existe com o cliente e nunca vai a banco nem log). Permite vários dispositivos e não é rotacionado. A migration V8 apagou os refresh tokens existentes (estavam em texto puro): todo usuário precisa fazer login uma vez após o deploy (aceitável antes do go-live).
- **Senhas** com BCrypt força 12. A política (`@StrongPassword`) vale para cadastro e redefinição: mínimo de 8 caracteres, no máximo 72 bytes, com ao menos 1 número e 1 letra maiúscula.
- **Sem enumeração de usuários**: login responde o mesmo 401 para e-mail inexistente e senha errada (inclusive no tempo de resposta), e `forgot-password` responde sempre 202.
- **Token de redefinição**: UUID com validade de 1 hora, guardado apenas como **hash SHA-256** e consumido de forma atômica. Após a redefinição, todos os refresh tokens do usuário e os demais tokens de reset pendentes são revogados.
- **Logs sem dados sensíveis**: nunca registram token, hash completo, senha ou e-mail. Falhas são logadas com `userId` e tipo da exceção.
- **CORS** liberado apenas para `FRONTEND_URL`, sem `allowCredentials` (a API usa Bearer no header, sem cookie). CSRF desabilitado (API stateless).
- **Access token x troca de senha**: redefinir ou alterar a senha grava `users.password_changed_at`, e o `ActiveAccountValidator` recusa (401) o JWT com `iat` anterior a ele, sem lista de tokens revogados ([ADR-004](docs/adr/ADR-004-invalidar-access-token-apos-troca-de-senha.md)). O JWT tem precisão de segundos: um token emitido no mesmo segundo, antes da troca, ainda passa.
- **Reset pendente**: índice único parcial garante no máximo 1 token de redefinição não usado por usuário (pedidos simultâneos de `forgot-password` deixam 1 pendente).
- **Limpeza agendada**: `ExpiredTokenCleaner` apaga em lotes de 1000 os refresh tokens e tokens de redefinição expirados, todo dia às 03:00 (`app.token-cleanup.cron`, fuso `business.zone`).
- **Executor `@Async`**: pool limitado em `spring.task.execution.*` (2 threads fixas; só cresce até 4 quando a fila de 100 enche); acima disso a tarefa é descartada com `WARN` (hoje só o e-mail de redefinição, o rate limit é a AF-043).

- **Conta ativa**: o `JwtDecoder` valida assinatura, expiração e, via `ActiveAccountValidator`, se a conta existe, está ativa e não trocou a senha depois da emissão do token (uma consulta por PK por requisição autenticada). Token de conta desativada responde o mesmo 401 do token inválido.

Rotas públicas: `/api/v1/auth/**`, `/api/v1/portfolio/**` e a documentação Swagger. Todo o resto exige JWT.

---

## 🗄️ Banco de dados

PostgreSQL com migrations em `src/main/resources/db/migration`:

| Migration | Conteúdo |
|---|---|
| `V1__init_schema.sql` | Schema core: usuários, perfis, veículos, vendas, clientes, fluxo de caixa; ENUMs, índices e chaves UUID |
| `V2__create_refresh_tokens.sql` | Tabela `refresh_tokens` |
| `V3__create_password_reset_tokens.sql` | Tabela `password_reset_tokens` |
| `V4__hash_password_reset_tokens.sql` | Token de redefinição passa a ser armazenado como hash (`token_hash`) |
| `V5__add_user_active_and_profile_specialties.sql` | `users.active` (soft delete) e `user_profiles.specialties` |
| `V6__add_vehicle_details.sql` | `vehicles`: cor, motor, câmbio e combustível (ENUMs `transmission_type` e `fuel_type`) e CHECKs de ano, km e preço |
| `V7__vehicle_list_support.sql` | `vehicles.status` NOT NULL, `deleted_at` (soft delete) e índice parcial `(user_id, status, created_at DESC)` da listagem |
| `V8__token_security_hardening.sql` | Refresh token como hash (`token_hash`, tokens antigos apagados), `users.password_changed_at`, índice único parcial de reset pendente por usuário e índices em `expires_at` |
| `V9__drop_redundant_indexes.sql` | Remove `idx_users_email`, `idx_users_slug` e `idx_vehicles_user_id` (duplicam o `UNIQUE` e o prefixo do índice da V7; a FK de `vehicles` fica sem índice total, ver backlog #34) |

O Hibernate roda com `ddl-auto: validate`: quem altera o schema é sempre o Flyway.

---

## 🚀 Como executar localmente

**Pré-requisitos:** Java 21, Maven 3.9+ e Docker.

1. **Configure o ambiente**

   ```bash
   cp .env.example .env
   ```

   Preencha os valores (veja [Variáveis de ambiente](#-variáveis-de-ambiente)). O `.env` é carregado automaticamente na inicialização pelo `dotenv-java`, sem precisar exportar nada no terminal.

2. **Suba o banco**

   ```bash
   docker compose up -d db        # PostgreSQL em localhost:5432
   docker compose up -d pgadmin   # opcional: pgAdmin em http://localhost:5050
   ```

3. **Rode a API com o profile `dev`**

   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=dev
   ```

   A API sobe em `http://localhost:8080`, e o Flyway aplica as migrations automaticamente.

4. **E-mail em dev (opcional):** por padrão a API envia para um SMTP local sem autenticação em `localhost:1025`. Use qualquer captura de e-mail local (ex.: Mailpit ou MailHog) para ver os e-mails de redefinição. Sem SMTP, o envio falha apenas no log e a API continua respondendo normalmente.

### Profiles

| Profile | Uso |
|---|---|
| *(nenhum)* | Só a configuração base (`application.yml`), que não define banco nem Cloudinary: é preciso passar `spring.datasource.*` e `cloudinary.*` por propriedade. As variáveis `DATABASE_URL` e `CLOUDINARY_*` só são lidas pelos profiles `dev` e `prod` |
| `dev` | Banco local com defaults, SQL no log, SMTP local sem TLS, logs `DEBUG` em `com.autofolio` |
| `prod` | Exige todas as credenciais (banco, SMTP, JWT), SMTP com STARTTLS, logs `INFO` |

---

## 🔑 Variáveis de ambiente

| Variável | Obrigatória | Descrição |
|---|---|---|
| `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_DB` | sim | Credenciais do PostgreSQL (usadas pela API e pelo Docker Compose) |
| `DATABASE_URL` | prod | URL JDBC. Em dev, o padrão é `jdbc:postgresql://localhost:5432/autofolio_dev` |
| `JWT_SECRET` | sim | Chave HS256 com **no mínimo 32 bytes** (a API não sobe com chave menor) |
| `FRONTEND_URL` | prod | Origem liberada no CORS e base do link de redefinição de senha. Padrão: `http://localhost:5173` |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | sim (`dev` e `prod`) | Credenciais do Cloudinary. Sem elas o contexto não sobe |
| `MAIL_HOST` | prod | Servidor SMTP. Padrão de dev: `localhost` |
| `MAIL_PORT` | não | Porta SMTP. Padrão: `1025` em dev, `587` em prod |
| `MAIL_USER`, `MAIL_PASS` | prod | Credenciais SMTP |
| `MAIL_FROM` | não | Remetente dos e-mails. Padrão: `noreply@autofolio.com` |
| `PGADMIN_DEFAULT_EMAIL`, `PGADMIN_DEFAULT_PASSWORD` | não | Acesso ao pgAdmin local |

> Nunca commite o `.env`: ele já está no `.gitignore`.

---

## 🧪 Testes

```bash
# Comando oficial (DoD): unitários + integração na mesma JVM, em ordem aleatória (precisa do Docker)
mvn test -Dtest='*Test,*IT' -Dsurefire.runOrder=random

mvn test                    # *Test e *IT (o surefire roda os dois; precisa do Docker)
mvn test -Dtest='*Test'     # só unitários e de controller (sem Docker)
mvn test -Dtest='*IT'       # só testes de integração (PostgreSQL real via Testcontainers)
mvn test -Pexternal-tests   # sob demanda: só os testes @Tag("external") (rede e credenciais reais)
mvn verify                  # *Test + *IT + relatório JaCoCo + check de cobertura (>= 80%)
```

- **Integração** usa Testcontainers com um PostgreSQL singleton compartilhado (`AbstractPostgresIT`). Precisa do Docker rodando e não toca no banco local.
- **`ApplicationContextIT`** sobe o contexto completo sem profile e sem mocks, para garantir que todos os beans são criados.
- Os testes nunca enviam e-mail de verdade.
- O surefire inclui `**/*Test.java` e `**/*IT.java` (não há failsafe): `mvn test` e `mvn verify` rodam unitários e integração na mesma JVM. O `-Dtest=...` do comando oficial só acrescenta a ordem aleatória.
- A subida valida `JWT_SECRET` (mínimo 32 bytes) e `CLOUDINARY_*` (`JwtProperties`, `CloudinaryProperties`): valor ausente ou inválido impede a aplicação de iniciar.
- O compilador roda com `-Xlint:all` e mostra os warnings; hoje restam só 5 de JSR-305 ausente (aceitos, backlog H18).
- `CloudinaryIntegrationTest` faz upload real e é `@Tag("external")`: o surefire exclui a tag por padrão (`test.excludedGroups`), então nenhum dos comandos acima o roda. Execute-o só com `mvn test -Pexternal-tests`. Tem timeout (60 s) e é ignorado se `CLOUDINARY_*` não estiverem no ambiente ou no `.env`. **Atenção na IDE:** o IntelliJ não aplica o filtro de tag do surefire ao rodar "All Tests", então quem tem `CLOUDINARY_*` no `.env` faz upload real. Para evitar, rode a suíte pelo Maven ou exclua a tag `external` na configuração de execução (Run Configuration → Tags: `!external`).

**Cobertura (JaCoCo):** o `mvn test` gera o relatório em `target/site/jacoco/index.html`, e o `mvn verify` falha se algum `*Service` (pacotes de domínio) ficar abaixo de **80% de linhas ou de branches**. O `CloudinaryIntegrationTest` (`@Tag("external")`) não entra na medição.

**Checkstyle** (estilo Google com indentação de 4 espaços, regras em `config/checkstyle/checkstyle.xml`): roda automaticamente na fase `validate` (portanto em `mvn test`, `mvn package` etc.) e **falha o build** em qualquer violação, em `src/main` e `src/test`. Para rodar isolado:

```bash
mvn checkstyle:check    # deve terminar com 0 violações
```

Supressões justificadas ficam em `config/checkstyle/suppressions.xml`. Decisão e justificativa: [ADR-002](docs/adr/ADR-002-estilo-de-codigo-checkstyle-google-4-espacos.md) (e ADR-001 §7.3).

**IDE:** configure 4 espaços de indentação, 8 de continuação, 100 colunas e a ordem de imports do Google (estáticos primeiro, uma linha em branco entre o grupo estático e os demais), ou importe o `config/checkstyle/checkstyle.xml` no plugin CheckStyle-IDEA.

---

## 📐 Padrões de desenvolvimento

**Agentes de IA:** comecem pelo [AGENTS.md](AGENTS.md) (o [CLAUDE.md](CLAUDE.md) o importa), que explica o discovery progressivo, as ADRs e o processo de entrega.

As regras obrigatórias de engenharia (logs e rastreabilidade, contrato de erro, segurança, configuração, testes, qualidade e processo de entrega) estão na **[ADR-001](docs/adr/ADR-001-padroes-obrigatorios-de-engenharia.md)**. Decisões transversais novas entram como novas ADRs em `docs/adr/`.

Pendências técnicas e débitos ficam em [docs/backlog.md](docs/backlog.md). Para os cards AF-020 em diante, a fonte é o roadmap revisado (`doc/AutoFolio_Roadmap_Revisado.md`, fora do git); o `doc/AutoFolio_Roadmap_Sprints.docx` segue como original. Pontos em que a implementação diverge do roadmap por decisão consciente (AF-001 `master`, AF-015 `ProblemDetail`, AF-016 `yearMod` obrigatório, AF-014 502 do upload, AF-018 a AF-027 e AF-039/040 404 em vez de 403, AF-020 upload em lotes de 5, AF-021 `DELETE` da foto apaga a mídia, AF-022 `SALE`, AF-044 deploy em `master`) estão na seção "Desvios conscientes do roadmap" da ADR-001 e na [ADR-003](docs/adr/ADR-003-404-para-recurso-de-outro-usuario.md).

**Branches e PRs:** formato das branches, fluxo `feature/AF-XXX` → `develop` → `master` e merge commit (sem squash) estão na [ADR-001 §8.7](docs/adr/ADR-001-padroes-obrigatorios-de-engenharia.md).

**Commits** ([Conventional Commits](https://www.conventionalcommits.org/) com o id do card):

```
feat(AF-008): implement user registration endpoint
fix(AF-025): revert vehicle status on sale error
chore(AF-003): configure docker-compose local env
```

**Definition of Done**

- Critérios de aceite do card verificados.
- Testes unitários da lógica de negócio, com cobertura ≥ 80% no módulo.
- Sem violações de lint/formatação.
- Endpoint documentado no Swagger (`@Operation`, `@ApiResponse`).
- PR mergeado em `develop` sem conflitos.

---

## 🗺️ Roadmap

12 sprints de 2 semanas (Fase 1 — MVP). Backend nas sprints 0–6, DevOps na 7, frontend nas 8–11 e go-live na 12.

| Sprint | Foco | Status |
|---|---|---|
| 0 | Fundação: skeleton, Docker Compose, Flyway (schema completo), Cloudinary | ✅ Concluída |
| 1 | Auth: Spring Security, register, login JWT, refresh, recuperação e redefinição de senha | ✅ Concluída |
| 2 | Perfil do vendedor + CRUD de veículos | 🚧 Em andamento |
| 3 | Fotos (Cloudinary) + registro de vendas e estorno | |
| 4 | Fluxo de caixa + clientes (LGPD) | |
| 5 | Portfólio público + dashboard de KPIs + e-mails | |
| 6 | Relatórios CSV/PDF, Swagger completo, testes | |
| 7 | DevOps: VPS, Docker prod, Nginx + HTTPS, CI/CD, backup, monitoramento | |
| 8–11 | Frontend (React + Vite) | |
| 12 | QA e go-live | |

---

Desenvolvido por Luiz Henrique Albuquerque Coelho · Licença [Apache 2.0](LICENSE).

# ADR-005: Rate limit na aplicação com Bucket4j

**Status:** Accepted
**Date:** 2026-11-17
**Deciders:** Luiz Henrique Albuquerque Coelho (dono do produto e do repositório)
**Relacionada a:** [ADR-001](ADR-001-padroes-obrigatorios-de-engenharia.md) §1.6, §2, §3, §4 e §5.5; backlog #3, #4 (decisão D1)

## Context

Endpoints que confirmam credencial ou recebem tráfego anônimo precisam de rate limit antes do go-live: login, `POST /auth/forgot-password`, `DELETE /users/me`, `PATCH /users/me/password` (ambos confirmam a senha), a reativação de conta ([ADR-006](ADR-006-desativacao-e-anonimizacao-da-conta-do-vendedor.md)) e o `POST /portfolio/{slug}/contact`, cujo card pede 5 contatos por hora por IP. A API é stateless, roda numa VPS única atrás do Nginx e já tem executor `@Async` limitado e limpeza agendada.

A recomendação da revisão do roadmap era o Nginx (`limit_req`); o dono decidiu pela aplicação (opção B), e esta ADR registra a decisão e as consequências.

## Decision

O rate limit é implementado **na aplicação com Bucket4j** (token bucket), em um filtro/interceptor em `shared/` que lê a política declarada por endpoint. A dependência `com.bucket4j:bucket4j-core` é aprovada pelo dono para o card AF-076 (ADR-001 §5.5); a versão é fixada no card.

- **Chave do limite:** usuário autenticado (`userId` do JWT) quando houver; IP do cliente no anônimo (login, forgot-password, reativação, contato). O login tem um **segundo bucket por conta** (hash do e-mail com sal, nunca o e-mail), além do bucket por IP, contra credential stuffing distribuído.
- **Políticas** (valores iniciais, configuráveis por propriedade `app.rate-limit.*`, nunca duplicados em código): login, forgot-password e reativação por IP; `DELETE /users/me` e `PATCH /users/me/password` por usuário; contato do portfólio 5 por hora por IP.
- **Estado em memória por instância.** Os buckets vivem num mapa limitado e com expiração (ver Consequências).
- **IP real atrás do Nginx:** `server.forward-headers-strategy=native` com `server.tomcat.remoteip.internal-proxies` restrito ao Nginx do compose, e o Nginx **sobrescreve** `X-Forwarded-For` com `$remote_addr` (`proxy_set_header X-Forwarded-For $remote_addr`, **sem** `$proxy_add_x_forwarded_for`), para a aplicação nunca aceitar IP forjado pelo cliente. A porta da API não é publicada no host.
- **Onde roda:** num filtro, **depois do `RequestIdFilter`** e antes do DispatcherServlet. Como o `GlobalExceptionHandler` não alcança exceção de filtro, o próprio filtro escreve a resposta: `429 Too Many Requests` em `application/problem+json` com `requestId` e `timestamp` (ADR-001 §1.5 e §2) e header `Retry-After` em segundos. Coberto por IT.
- **Log (sem inundação sob ataque):** **um** WARN por chave mascarada e política em cada janela (hash truncado com sal, nunca IP nem e-mail; ADR-001 §1.6), mais uma contagem periódica de bloqueios por política em INFO. Nunca um WARN por requisição bloqueada (ADR-001 §1.1).

## Options Considered

### Opção A: Nginx `limit_req` (recomendada na revisão do roadmap, pelo techlead; não escolhida)

| Dimensão | Avaliação |
|---|---|
| Complexidade | Baixa: configuração no Nginx, sem código nem dependência |
| Precisão | Só `r/s` e `r/m` (não existe "5/h"); `burst` em vez de janela; chave por IP da conexão, sem conhecer o usuário autenticado |
| Observabilidade | Log do Nginx; a API não sabe que houve bloqueio; 429 em `problem+json` exige `error_page` |
| Risco | Política espalhada fora do repositório da aplicação e dependente do deploy; não protege em dev nem em teste |

### Opção B: Bucket4j na aplicação (escolhida pelo dono)

| Dimensão | Avaliação |
|---|---|
| Complexidade | Média: dependência nova, filtro, mapa de buckets, propriedades e testes |
| Precisão | Janela real ("5 por hora"), chave por usuário ou IP, política por endpoint no código e testável |
| Observabilidade | 429 no contrato de erro da API, com `requestId`, log com a política |
| Risco | Estado em memória (não distribui); consumo de memória por chave; depende de IP confiável atrás do proxy |

## Trade-off Analysis

A opção A é mais barata e barra antes do Tomcat, mas não expressa a política pedida (5 por hora), não distingue usuário de IP e fica fora do código e dos testes. A opção B custa uma dependência e cuidado com memória e com o IP, em troca de política testável, 429 no contrato único de erro e limite por usuário autenticado. O dono preferiu a B.

## Consequences

- **Estado por instância:** correto para a VPS única atual. Com mais de uma instância o limite efetivo multiplica por instância; isso exige backend distribuído (Redis ou banco) e vira **nova decisão/ADR**, não ajuste silencioso.
- **Memória limitada (ADR-001 §4):** o mapa de buckets tem teto de chaves (propriedade) e expiração por inatividade, com varredura agendada no molde do `ExpiredTokenCleaner`. Implementação sem dependência extra (`ConcurrentHashMap` mais varredura); Caffeine ou similar só com nova aprovação (§5.5). Estourado o teto, chaves novas usam um bucket global compartilhado, de modo que um ataque com muitos IPs não cresce a memória nem escapa do limite. **Trade-off aceito:** sob ataque distribuído esse bucket global pode bloquear também os anônimos legítimos daquela política (o atacante degrada o login de todos); preferimos isso a crescer memória sem teto. A entrada no modo global gera um ERROR (uma vez) e a saída um INFO, para o alerta (ADR-001 §1.1).
- **IP forjável se mal configurado:** a configuração do Nginx e do Spring acima faz parte do critério de aceite das AF-042/043 e é verificada na AF-040; sem ela o limite por IP é contornável.
- **Reinício zera os contadores:** aceito (a janela é curta e o risco é abuso, não perda de dado).
- **Novo endpoint sensível** declara a política na sua anotação/configuração e ganha teste de 429.
- Os itens #3 e #4 do backlog são cumpridos pelo card AF-076; a AF-032 só aplica a política `contact`.
- **Reaberto se:** houver mais de uma instância da API, ou se a política precisar de estado compartilhado.

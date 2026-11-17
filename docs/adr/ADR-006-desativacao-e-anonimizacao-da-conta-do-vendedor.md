# ADR-006: Desativação reativável por 30 dias e anonimização da conta do vendedor

**Status:** Accepted
**Date:** 2026-11-17
**Deciders:** Luiz Henrique Albuquerque Coelho (dono do produto e do repositório)
**Relacionada a:** [ADR-001](ADR-001-padroes-obrigatorios-de-engenharia.md) §1.6, §3 e §5.6; [ADR-003](ADR-003-404-para-recurso-de-outro-usuario.md); [ADR-005](ADR-005-rate-limit-na-aplicacao-com-bucket4j.md); backlog #8 (decisão D3)

## Context

`DELETE /users/me` hoje apenas desativa a conta (`active=false`; o `ActiveAccountValidator` recusa o JWT). Falta o caminho de volta (reativação) e o cumprimento da LGPD: o titular que pede a exclusão tem direito a ter os dados pessoais removidos, enquanto o histórico de vendas, caixa e veículos deve continuar íntegro (chaves estrangeiras e contabilidade do próprio vendedor). A anonimização de **clientes** (compradores) já está na AF-027; este ADR trata da conta do **vendedor**.

## Decision

Desativação **reativável por 30 dias**, depois **anonimização irreversível por job**.

- **Desativação:** `DELETE /users/me` (comportamento atual) passa a gravar `users.deactivated_at` (migration nova), revoga os refresh tokens e deixa o portfólio indisponível (404, AF-030/031).
- **Reativação:** `POST /auth/reactivate` com e-mail e senha, aceita só dentro do prazo e enquanto a conta não foi anonimizada; zera `deactivated_at`, volta `active=true` e responde como login (tokens novos). **Toda falha devolve o mesmo 401 genérico** (credencial errada, fora do prazo, anonimizada, e-mail inexistente ou conta já ativa), para não permitir enumerar contas (ADR-001 §3). O login comum de conta desativada continua recusado com o mesmo 401. O endpoint tem rate limit pela [ADR-005](ADR-005-rate-limit-na-aplicacao-com-bucket4j.md).
- **Prazo:** propriedade `app.account.reactivation-days` (padrão 30), mapeada no yml (ADR-001 §5.2).
- **Anonimização:** job agendado (molde do `ExpiredTokenCleaner`: lotes, `skip locked`, cron em propriedade) seleciona contas com `deactivated_at` anterior ao prazo e `anonymized_at` nulo e, numa transação por conta: troca nome, e-mail e slug por valores não identificáveis e únicos (e-mail em domínio reservado `.invalid`, slug neutro), limpa o perfil (bio, telefone, cidade, especialidades, `photo_url`), invalida a senha, apaga tokens e grava `anonymized_at`. O `public_id` da foto de perfil entra em `media_cleanup` na mesma transação (a remoção no Cloudinary segue o outbox da AF-020). **Terceiros do vendedor:** na mesma transação por conta, o job também anonimiza os `clients` do vendedor (a rotina de anonimização da AF-027) e apaga os `portfolio_leads` (nome, e-mail e telefone de quem fez contato; tabela da AF-032, que já nasce com essa regra), porque seriam PII de terceiros retida sem finalidade numa conta inacessível. **Fotos de veículo:** com o portfólio fora do ar e sem finalidade, o `public_id` de cada foto vai para `media_cleanup` e as linhas de `vehicle_photos` são removidas (o histórico de vendas fica sem foto). Veículos, vendas e lançamentos permanecem, sem dado pessoal, inacessíveis por API.
- **Anonimizada é terminal:** a reativação responde o mesmo 401 genérico (o e-mail original deixou de existir e fica livre para novo cadastro).
- **Falha no job:** a falha numa conta registra ERROR com `userId` e tipo da exceção (stacktrace uma única vez, ADR-001 §1.8), o job segue para a próxima conta, e cada lote termina com um INFO de contagem (anonimizadas e falhas).
- **Logs:** só contagens e `userId`, nunca e-mail, nome ou slug (ADR-001 §1.6).

## Options Considered

### Opção A: só desativação reativável, sem anonimização

| Dimensão | Avaliação |
|---|---|
| Complexidade | Mínima |
| Conformidade LGPD | Não atende: dados pessoais ficam indefinidamente |

### Opção B: desativação reativável por 30 dias e anonimização por job (escolhida)

| Dimensão | Avaliação |
|---|---|
| Complexidade | Média: duas colunas, endpoint, job e testes |
| Conformidade LGPD | Atende, com janela de arrependimento |
| Risco | Job irreversível: exige teste forte e prazo configurável |

### Opção C: anonimização imediata no `DELETE`

| Dimensão | Avaliação |
|---|---|
| Complexidade | Baixa (sem job nem reativação) |
| Risco | Sem volta para exclusão acidental ou de conta tomada |

## Trade-off Analysis

A opção A deixa o produto fora da LGPD; a C é irreversível no primeiro clique. A B dá o arrependimento por 30 dias e entrega a anonimização sem intervenção manual, ao custo de um job e de uma coluna de estado. O prazo configurável permite ajustar sem deploy de código.

## Consequences

- **Fica mais fácil:** atender pedidos de exclusão; reutilizar o padrão de job e o `media_cleanup`.
- **Fica mais difícil:** nada de hard delete do usuário; o #34 do backlog (índice total de `vehicles(user_id)`) continua só para o caso de hard delete futuro.
- AF-030/031: conta com `active=false` ou anonimizada responde 404 no portfólio.
- Toda mudança de schema é migration nova (ADR-001 §5.6): `deactivated_at` e `anonymized_at`.
- Implementação no card AF-075 (Sprint 4), depois da AF-020 (precisa do `media_cleanup`).
- **Reaberto se:** o produto passar a ter contas de equipe/multiusuário ou exigir retenção legal maior que 30 dias.

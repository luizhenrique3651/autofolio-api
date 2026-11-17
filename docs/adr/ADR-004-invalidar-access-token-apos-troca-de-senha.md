# ADR-004: Invalidar o access token após a troca de senha com `password_changed_at`

**Status:** Accepted
**Date:** 2026-11-17
**Deciders:** Luiz Henrique Albuquerque Coelho (dono do produto e do repositório)
**Relacionada a:** [ADR-001](ADR-001-padroes-obrigatorios-de-engenharia.md) §3 e §4; backlog #2

## Context

Redefinir ou alterar a senha revoga os refresh tokens, mas o access token (JWT HS256, 1 h) já emitido continua válido até expirar. Quem roubou um token antes da troca (justamente o motivo de a vítima trocar a senha) segue autenticado por até 1 hora. O JWT é stateless e o `ActiveAccountValidator` já consulta a conta por chave primária a cada requisição autenticada (regra "só conta ativa autentica").

## Decision

A tabela `users` ganha `password_changed_at` (nullable; V8). Redefinição de senha (`PasswordResetService`) e troca autenticada (`UserRepository.updatePassword`) gravam o instante da troca. O `ActiveAccountValidator` lê `active` e `password_changed_at` **na mesma consulta** (projeção `AccountState`, sem consulta extra) e recusa com 401, igual ao token inválido, o JWT cujo `iat` é anterior à troca.

O `iat` tem precisão de segundos; o instante da troca é truncado para segundos antes de comparar. Assim o token emitido no login logo após a troca, no mesmo segundo, não é recusado. O custo é uma janela de até 1 segundo em que um token emitido antes da troca ainda passa.

## Options Considered

### Opção A: blacklist de tokens (tabela ou cache com `jti`)

| Dimensão | Avaliação |
|---|---|
| Complexidade | Alta: `jti` em todo token, tabela nova, limpeza, consulta por token |
| Custo por requisição | Consulta extra (ou cache em memória: dependência nova, ADR-001 §5.5) |
| Precisão | Exata, e revoga um token específico (logout) |

### Opção B: versionamento de token (`token_version` no usuário e no claim)

| Dimensão | Avaliação |
|---|---|
| Complexidade | Média: claim novo, coluna, incremento em cada evento de revogação |
| Custo por requisição | Nenhum extra (reaproveita a consulta da conta) |
| Precisão | Exata, sem a janela de 1 s; invalida todos os tokens do usuário, não um só |

### Opção C: `password_changed_at` x `iat` (escolhida)

| Dimensão | Avaliação |
|---|---|
| Complexidade | Baixa: uma coluna e uma comparação no validador existente |
| Custo por requisição | Nenhum extra (mesma consulta, mais uma coluna) |
| Precisão | Segundos; a janela de 1 s descrita acima |

## Trade-off Analysis

A blacklist só vale o custo se houver necessidade de revogar um token específico (logout), que o produto não tem: o logout é no cliente. O versionamento elimina a janela de 1 s, mas exige claim novo e invalida os tokens já emitidos na migração. `password_changed_at` resolve o risco real (token roubado antes da troca) sem estado novo por token e sem custo por requisição, aceitando a janela de 1 segundo. Como o refresh token é revogado na mesma operação, o atacante não renova a sessão.

## Consequences

- **Fica mais fácil:** adicionar outros eventos que invalidam sessões (basta atualizar a mesma coluna); a regra mora num ponto só, o validador.
- **Fica mais difícil:** revogar um access token específico; isso exigiria a Opção A ou B.
- **Reaberto se:** surgir logout no servidor, revogação por dispositivo ou exigência de janela zero (aí migrar para a Opção B).
- **Contrato para o front:** após `PATCH /users/me/password` o access token usado na própria chamada passa a responder 401; o cliente deve descartar os tokens e refazer o login com a nova senha.
- Novos fluxos que alteram a senha devem gravar `password_changed_at` (hoje: redefinição e troca autenticada).
- Token sem `iat`, com senha já trocada, é recusado (a API sempre emite `iat`).

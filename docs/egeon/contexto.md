# Contexto de passagem entre máquinas (Mac ⇄ Linux)

Este é o documento de passagem do trabalho da bancada Egeon na autofolio-api. Ele vai e volta entre as máquinas dentro do git:

- quem **sai** atualiza o arquivo e commita, e o dono faz o push;
- quem **chega** faz pull e lê o arquivo antes de qualquer coisa.

Como recriar a bancada numa máquina nova: [`recriar-bancada.md`](recriar-bancada.md).

---

## Protocolo

### Ao chegar (maestro)

1. Confira que a working tree está limpa: `git status`.
2. Atualize a develop: `git switch develop && git pull --ff-only origin develop`.
   - Se o pull **não** for fast-forward, pare. Não faça merge, rebase nem force; mostre ao dono `git log --oneline --graph develop origin/develop` e espere a decisão dele.
3. Leia este arquivo inteiro: **Estado atual** e a última linha do **Diário**.
4. Confira a bancada com `egeon bench`. Se as regras ou papéis divergirem do Anexo A do `recriar-bancada.md`, alinhe com um `egeon apply` mostrado ao dono antes.
5. Diga ao dono, em poucas linhas, onde paramos e qual é o próximo passo, e pergunte se segue.

### Ao sair (maestro, quando o dono disser que vai trocar de máquina)

1. **Prefira trocar entre tasks:** depois do commit da task, nenhum agente no meio de um ciclo.
   - Se for preciso sair no meio de uma task, commite o que existe como `wip(AF-XXX): <estado>` na develop. O commit final da task vem depois, sem reescrever o wip.
   - Registre em **Estado atual** em que etapa do ciclo a task parou (C1 do manual) e o que cada agente já entregou. Os agentes da outra máquina não terão a conversa.
2. Reescreva **Estado atual** (seção abaixo) e acrescente uma linha ao **Diário**.
3. Commite só este arquivo (e o wip, se houver): `docs(handoff): passagem <origem> -> <destino> (<task ou fase>)`. O commit leva a identidade git do dono, sem `Co-Authored-By`.
4. Não faça push: o push é do dono (ADR-001 §8.8). Peça a ele que rode `git push origin develop` e confira depois, com `git status -sb`, que não sobrou `ahead`.
5. Diga ao dono que a passagem está commitada, com o hash, e lembre-o de fazer o push antes de trocar de máquina.

### Regras

- Este arquivo descreve **estado**, não regra. Regra fica nas ADRs, no `AGENTS.md` e no `recriar-bancada.md`; decisão e pendência, no `docs/backlog.md`.
- Não cole aqui segredos, conteúdo do `.env`, dados pessoais nem logs brutos.
- Mantenha **Estado atual** curto, com no máximo uns 40 linhas. O **Diário** é só de acréscimo, uma linha por passagem.

---

## Estado atual

> Reescreva esta seção inteira a cada passagem.

- **Atualizado em:** 2026-11-26, no **Mac** (Egeon Deck macOS), saindo para o **Linux** (Egeon Rust/Flutter).
- **Último commit de trabalho:** `24b5bdf` (`docs: registrar decisões D1-D7 do dono ...`). **A passagem inclui o commit do lote HO** (`docs/egeon` e `AGENTS.md`); o hash dele vai no commit de handoff ou no aviso ao dono. Antes do HO, a develop local e a `origin/develop` estavam iguais.
- **Fase:** Sprint 2 encerrada (AF-009 a AF-019 entregues). Depois dela:
  - a limpeza do backlog foi concluída em 6 lotes (L0 a L4 e LR: `18117d4`, `35161db`, `0e8f718`, `a89a465`, `c28be03`, `0e5c190`);
  - o roadmap foi revisado e está em `docs/roadmap.md`;
  - as decisões D1 a D7 foram registradas em `24b5bdf`.
- **Em andamento:** nada. Nenhuma task aberta e working tree limpa.
- **Próximo passo:** começar a **Sprint 3**, AF-020 a AF-024 (fotos de veículos e vendas), pelos cards de `docs/roadmap.md`.
  - A AF-020 traz o Spring Retry (aprovado), o upload fora da transação, o outbox `media_cleanup`, uma ADR de mídia como critério de aceite e os limites de multipart.
  - Falta o dono confirmar o início ("pode começar a Sprint 3").
- **Backlog aberto (sem urgência):**
  - #31: modo git temporário; voltar ao fluxo de branch e PR quando o `gh` estiver autenticado; branches remotas antigas ainda não apagadas;
  - #32, #34, #35 e 9f. (O #33 não está aqui: foi absorvido na AF-046 e está na seção "Absorvidos em cards" do backlog.)
  - Nenhuma decisão do dono pendente.
- **Modo git:** temporário.
  - O maestro commita na develop depois do QA.
  - Sem branch e sem PR.
  - Push sempre pelo dono (ADR-001 §8.8).
- **Ambiente da máquina que chega (Linux):** primeira vez. Siga a Parte A do `recriar-bancada.md`, incluindo `.env`, Qodana e `mvn verify` verde, antes de montar a bancada.

---

## Diário de passagens

| Data | De → para | Último commit de trabalho | Resumo |
|---|---|---|---|
| 2026-11-26 | Mac → Linux | `24b5bdf` + commit do lote HO | Primeira passagem. Backlog limpo, D1 a D7 decididas, Sprint 3 por começar na AF-020. |

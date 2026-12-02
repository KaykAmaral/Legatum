# Versionamento de beneficiários

## Princípio

As instruções sucessórias são imutáveis depois de criadas. Cadastro, alteração e revogação sempre produzem uma nova linha em `succession_plans`; versões anteriores permanecem disponíveis no histórico.

## Estados e versões

- A primeira distribuição é criada como versão 1 e estado `ACTIVE`.
- Uma alteração marca a versão ativa como `SUPERSEDED` e cria a próxima versão como `ACTIVE`.
- Uma revogação marca a versão ativa como `SUPERSEDED` e cria a próxima versão como `REVOKED`.
- A versão `REVOKED` copia a distribuição revogada para preservar exatamente quais indicações deixaram de valer.
- Uma nova indicação depois de uma revogação continua a sequência numérica e volta ao estado `ACTIVE`.

Alterações e revogações exigem uma justificativa. A criação inicial pode não ter motivo de mudança porque ainda não existe versão anterior.

## Validações

Uma distribuição só é aceita quando:

- contém pelo menos um beneficiário;
- soma exatamente `100.0000%` usando precisão decimal;
- não repete o mesmo beneficiário;
- todos os usuários estão ativos;
- todos possuem papel `BENEFICIARY`;
- todos pertencem à mesma sessão da carteira;
- o ator é o titular vinculado à carteira;
- a carteira permanece em estado `ACTIVE`.

## Concorrência

Alterações de beneficiários e o início da análise usam o mesmo bloqueio pessimista na linha da carteira. O bloqueio permanece até o fim da transação.

Se a alteração adquirir o bloqueio primeiro, ela conclui a nova versão e a fotografia sucessória posterior utiliza essa versão. Se o início da análise adquirir o bloqueio primeiro, a carteira muda para `IN_SUCCESSION` e a alteração posterior é rejeitada.

## APIs

- `GET /api/portfolios/{portfolioId}/succession-plans`: histórico completo, da versão mais recente para a mais antiga.
- `POST /api/portfolios/{portfolioId}/succession-plans`: primeira distribuição ou nova versão ativa.
- `POST /api/portfolios/{portfolioId}/succession-plans/{planId}/revoke`: nova versão revogada.

Não existe endpoint que altere ou exclua diretamente uma versão histórica.

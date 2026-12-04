# Portabilidade, resgate e execução simulada

## Separação do fluxo

Cada processo admite uma única operação, escolhida pelo beneficiário de sua
própria parcela. O fluxo preserva três etapas distintas:

1. o beneficiário solicita `PORTABILITY` ou `REDEMPTION`;
2. um operador atribuído revalida e autoriza;
3. um operador atribuído revalida e executa a simulação.

A solicitação exige processo `ELIGIBLE` e move o processo para
`AWAITING_AUTHORIZATION`. A autorização move para `AUTHORIZED`; a execução
simulada bem-sucedida move para `COMPLETED`.

Portabilidade exige um destino, verificado na autorização. Resgate não aceita
destino de portabilidade.

## Valores e regra versionada

O valor bruto é a parcela preservada no processo. Portabilidade não possui
penalidade. Resgate usa `redemption_penalty` da mesma regra imutável vinculada ao
evento e ao processo:

```text
penalidade = arredondar(bruto × taxa / 100, 2)
líquido = bruto − penalidade
```

Os valores usam `NUMERIC`/`BigDecimal`; a penalidade monetária usa duas casas e
arredondamento `HALF_EVEN`.

## Autorização, revalidação e concorrência

Autorização e execução exigem papel `OPERATOR`, sessão correta e atribuição ao
processo. Em ambas as etapas são revalidados documentos, confirmações, prazo,
ausência de contestação e revisão humana quando exigida.

Solicitação, autorização, execução e contestação bloqueiam a mesma linha do
processo no banco. Isso serializa decisões concorrentes. Uma contestação que
alcance a operação muda seu estado para `BLOCKED` e remove a fotografia e o
instante da autorização.

A restrição única por processo impede outra operação para a mesma parcela. A
chave de idempotência torna a repetição da solicitação segura; uma execução já
concluída devolve o resultado persistido sem criar novo recibo ou alterar seu
instante.

## Rastreabilidade segura

A autorização preserva uma fotografia com processo, versão, regra e tipo. A
execução preserva um recibo explicitamente marcado como simulado. A linha do
tempo apresenta as três etapas. Logs registram somente identificadores, tipo,
ator e versão da regra, sem valores ou destino.

## Endpoints

- `POST /api/succession-cases/{caseId}/operations`
- `GET /api/operations/{operationId}`
- `POST /api/operations/{operationId}/authorization`
- `POST /api/operations/{operationId}/execution`

## Referências prioritárias

- OWASP Authorization Cheat Sheet: negação por padrão, autorização por relação
  com o recurso e nova verificação em cada etapa.
- OWASP Logging Cheat Sheet: eventos de segurança úteis sem valores financeiros,
  destino ou conteúdo pessoal.


## Fluxo na interface demonstrativa

O beneficiário informa o valor da própria parcela que deseja movimentar. O pedido e a execução revalidam o saldo disponível. A portabilidade exige uma instituição fictícia de destino. O resgate exibe desconto e líquido estimado. O operador acompanha a fila em Processos, autoriza e executa; o histórico registra ator e horário. O editor de patrimônio do investidor acrescenta ativos e não realiza saques.


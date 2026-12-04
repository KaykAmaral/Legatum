# Motor de jurisdições e revisão humana

## Premissas fictícias aprovadas

Os parâmetros demonstrativos estão consolidados no README. A versão 1 das
regras vigora desde `2026-01-01T00:00:00Z`:

- A: duas confirmações, 48 horas de contestação, sem revisão humana e 0% de
  penalidade de resgate;
- B: duas confirmações, 72 horas de contestação, revisão humana obrigatória e
  10% de penalidade de resgate;
- C: duas confirmações, 96 horas de contestação, revisão humana e parecer fiscal, com 5% de penalidade de resgate.

Esses valores não representam legislação real. Cada alteração futura deverá
criar uma nova versão; eventos e processos preservam o identificador da versão
que estava vigente na data do evento.

Para processos novos, a estrutura e o beneficiário podem estar em países
diferentes. Cada requisito usa a exigência maior entre os dois países, e o
resultado é registrado no próprio caso: número de documentos, confirmações,
prazo, revisão, parecer fiscal, penalidade e maioridade. Brasil usa 18 anos;
França e Alemanha, 21. Menores não podem solicitar operações. Casos anteriores
à migração V20 preservam a exigência documental original e não são bloqueados
por uma data de nascimento que nunca foi coletada.

## Parecer determinístico

O parecer informa código e versão da regra, resultado, condições e
impedimentos. Para o mesmo estado persistido, as mesmas condições produzem o
mesmo resultado.

As condições avaliadas são:

- os tipos documentais exigidos para a jurisdição;
- quantidade de confirmações distintas exigida pela versão da regra;
- encerramento do prazo de contestação;
- ausência de contestação aberta no evento ou processo;
- revisão humana aprovada, quando exigida.

A regra A avança para `ELIGIBLE` quando as condições comuns forem atendidas. A
regra B avança primeiro para `ANALYST_REVIEW` e permanece pendente até a decisão
humana.

## Revisão humana

Somente um analista atribuído ao processo pode revisar. A decisão exige
justificativa e é vinculada por SHA-256 ao processo, regra versionada, prazo e
conjunto documental avaliado. Uma restrição única impede duas decisões para o
mesmo contexto.

Uma aprovação leva o processo a `ELIGIBLE`; uma rejeição explícita leva a
`REJECTED`. A justificativa não é gravada nos logs.

## Endpoints

- `POST /api/succession-cases/{caseId}/jurisdiction-opinion`
- `POST /api/succession-cases/{caseId}/analyst-review`

- `POST /api/succession-cases/{caseId}/fiscal-opinion`

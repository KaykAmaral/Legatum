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

## Catálogo configurável

A migração V22 registra os países da demonstração em `demo_country_jurisdictions`.
Cada país ativo informa código, nome, moeda e código de regra. A regra vigente é
a versão mais recente de `jurisdiction_rules` cuja `effective_from` já passou.
Brasil, França e Alemanha permanecem associados a A, B e C. Um país novo pode
ser incluído por dados: criar sua regra fictícia versionada, com número de
documentos, maioridade e exigência de parecer fiscal na configuração, e depois
associar o código do país à regra. O cadastro só aceita países ativos com regra
vigente. Essa inclusão não exige alteração da lógica de negócio.

Uma versão nova recebe o próximo número para o mesmo código. Não se altera a
configuração de uma versão já usada. O processo guarda os identificadores das
versões da estrutura e do beneficiário, além dos parâmetros combinados e da
justificativa. Assim, publicar uma nova versão afeta apenas casos criados após
sua vigência; casos existentes continuam com os parâmetros originais.

Para processos novos, a estrutura e o beneficiário podem estar em países
diferentes. Cada requisito usa a exigência maior entre os dois países, e o
resultado é registrado no próprio caso: número de documentos, confirmações,
prazo, revisão, parecer fiscal, penalidade e maioridade. Brasil usa 18 anos;
França e Alemanha, 21. Menores não podem solicitar operações. Casos anteriores
à migração V20 preservam a exigência documental original e não são bloqueados
por uma data de nascimento que nunca foi coletada.

O cadastro permite escolher separadamente o país da estrutura e o de cada
beneficiário. A consulta do processo mostra ambos, as versões aplicadas, os
parâmetros efetivos e a explicação da combinação. As regras continuam fictícias;
o cadastro de um país não equivale a afirmar suas exigências legais reais.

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

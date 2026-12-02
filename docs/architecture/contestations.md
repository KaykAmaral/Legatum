# Contestações e bloqueios operacionais

## Escopo e vínculo

Uma contestação pertence exclusivamente a um processo ou a um evento. A API
rejeita requisições com os dois alvos ou sem alvo. Somente um beneficiário pode
abrir a contestação, dentro do prazo, e apenas quando estiver vinculado ao
processo afetado. No alvo por evento, esse vínculo é demonstrado por ao menos um
processo do beneficiário no evento.

Enquanto estiver `OPEN` ou `UNDER_REVIEW`, a restrição única por beneficiário e
alvo impede a repetição da mesma contestação aberta.

## Bloqueio dos processos e operações

A abertura bloqueia, em uma única transação, as linhas dos processos afetados.
Processos em `CONTESTATION_PERIOD` passam para `UNDER_CONTESTATION`. Operações
pendentes ou autorizadas passam para `BLOCKED`; uma autorização anterior perde
o instante e o retrato de autorização para não poder ser reaproveitada.

O bloqueio de linha (`FOR UPDATE`) é o protocolo de concorrência deste fluxo.
A execução da EP11 deverá adquirir a mesma linha do processo antes de executar,
de modo que abertura e execução sejam serializadas pelo banco. A EP14 deverá
submeter esse protocolo ao teste concorrente de ponta a ponta.

## Resolução humana

Somente um analista atribuído a ao menos um processo afetado pode resolver a
contestação, e apenas depois do encerramento do prazo. A decisão exige uma
justificativa persistida, mas seu conteúdo não aparece nos logs.

- `ACCEPTED`: rejeita todos os processos afetados e mantém suas operações
  bloqueadas.
- `DISMISSED`: devolve processos em `UNDER_CONTESTATION` para
  `CONTESTATION_PERIOD`, desde que não exista outra contestação aberta que os
  alcance.

A resolução é única e integra a linha do tempo do processo junto da abertura.

## Endpoints

- `POST /api/contestations`
- `POST /api/contestations/{contestationId}/resolution`

## Referências prioritárias

- OWASP Authorization Cheat Sheet: negação por padrão, vínculo com o recurso e
  autorização em cada operação.
- OWASP Logging Cheat Sheet: registro de identificadores e decisão, sem motivo
  da contestação, justificativa da resolução ou conteúdo documental.


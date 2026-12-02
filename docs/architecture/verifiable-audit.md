# Auditoria verificável e relatório consolidado

## Registro transacional e append-only

As ações de sucessão registram auditoria persistente na mesma transação da
alteração de negócio. Se a operação falhar, o evento de auditoria também é
desfeito.

Cada evento contém sessão, sequência, ator, papel, ação, instante, entidade,
processo, evento sucessório, regra aplicável e estados anterior e posterior.
Os estados são metadados mínimos: não incluem documentos, declarações,
justificativas, valores financeiros, destinos ou credenciais.

A aplicação fornece apenas inclusão e leitura. Não há endpoint nem método do
repositório de aplicação para atualizar ou excluir auditorias. Alterações
administrativas diretas no banco ficam fora das funções comuns e são detectadas
pela verificação da cadeia quando atingem um elo existente.

## Sequência e cadeia SHA-256

Antes de acrescentar um evento, a transação bloqueia a linha da sessão. Esse
bloqueio serializa inclusões concorrentes e permite calcular, sem colisões:

- o próximo `sequence_number`;
- o `previous_hash`, ou 64 zeros no primeiro evento;
- o `current_hash` SHA-256 dos campos canônicos e do hash anterior.

Estados JSON são normalizados pelo PostgreSQL antes do cálculo. Instantes são
preservados em UTC com precisão de microssegundos. A verificação relê toda a
sessão, recalcula os hashes e aponta sequências inválidas, ausentes ou com elo
anterior divergente.

## Controle de acesso

A auditoria e o relatório de um processo reutilizam exatamente o acesso do
processo: beneficiário somente para sua parcela; analista e operador somente
quando atribuídos. A verificação global da integridade da sessão é restrita ao
papel `ANALYST` e não retorna os eventos.

Não existem rotas de alteração ou exclusão.

## Relatório consolidado

O relatório é limitado a um processo e apresenta:

- evento e estado atual;
- regra, código e versão;
- total de eventos auditados;
- contagem por ação;
- primeiro e último instante;
- resultado atual da verificação da cadeia da sessão.

## Endpoints

- `GET /api/succession-cases/{caseId}/audit`
- `GET /api/succession-cases/{caseId}/audit-report`
- `GET /api/audit/verification`

## Referências prioritárias

- OWASP Logging Cheat Sheet: eventos consistentes, integridade, proteção e
  exclusão de dados que não devem aparecer nos registros.
- OWASP Authorization Cheat Sheet: negação por padrão e autorização por relação
  com o processo em cada consulta.


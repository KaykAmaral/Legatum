# Patrimônio, histórico e fotografia

## Consulta patrimonial

As rotas `GET /api/portfolios` e `GET /api/portfolios/{portfolioId}` retornam apenas carteiras pertencentes ao titular autenticado e à sua sessão demonstrativa.

A resposta reúne:

- carteira e situação atual;
- ativos, quantidades e preços unitários;
- valor monetário de cada posição;
- valor total da carteira;
- versão ativa das instruções;
- distribuição e percentuais vinculados à versão ativa.

Quantidades, preços, valores e percentuais utilizam `BigDecimal`. Valores monetários apresentados são arredondados para duas casas com `HALF_EVEN`; os valores originais permanecem preservados com a precisão do banco.

## Histórico

Planos sucessórios não são sobrescritos. A consulta apresenta somente a versão `ACTIVE`, mas as versões `SUPERSEDED` e `REVOKED` permanecem armazenadas para rastreabilidade. A API permite cadastro, alteração e revogação de beneficiários. A demonstração interativa permite ao investidor adicionar e remover pessoas e alterar percentuais.

## Fotografia patrimonial

Antes do início da análise, o backend captura uma fotografia imutável contendo:

- ativos e identificadores;
- quantidades, preços e valores calculados;
- moeda e valor total;
- identificador e versão do plano ativo;
- distribuição e percentuais da versão aplicada;
- instante da captura e sessão de origem.

O objeto capturado não depende de consultas posteriores. Alterações futuras no patrimônio não mudam a fotografia. A criação do evento sucessório persiste a fotografia em `succession_events.asset_snapshot`.

## Concorrência

O início da análise ocorre em uma transação que bloqueia a linha da carteira com `SELECT ... FOR UPDATE`. Dentro da mesma transação, o backend:

1. valida sessão, titular e estado atual;
2. captura ativos e instruções;
3. altera a carteira de `ACTIVE` para `IN_SUCCESSION`.

Operações futuras que alterem patrimônio ou instruções deverão adquirir o mesmo bloqueio antes de validar o estado. Assim, uma alteração e o início da sucessão não podem confirmar simultaneamente sobre versões incompatíveis.

Carteiras em `IN_SUCCESSION` ou `CLOSED` rejeitam uma nova transição ou alteração direta.

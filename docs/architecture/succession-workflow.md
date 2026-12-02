# Eventos e processos sucessórios

## Comunicação do evento

Somente um beneficiário ativo presente na distribuição vigente pode comunicar o evento de uma carteira. O backend valida papel, sessão e vínculo antes de confirmar a operação.

Dentro de uma única transação, o sistema:

1. bloqueia a carteira;
2. captura a fotografia patrimonial e a versão ativa das instruções;
3. confirma que o comunicante pertence à distribuição capturada;
4. seleciona a regra jurisdicional vigente na data do evento;
5. calcula o prazo de contestação usando a regra selecionada;
6. cria o evento sucessório;
7. cria um processo por beneficiário e parcela;
8. cria uma notificação interna para cada beneficiário;
9. altera a carteira para `IN_SUCCESSION`.

Qualquer falha desfaz toda a transação, inclusive o congelamento da carteira.

## Regra jurisdicional

A regra é selecionada pelo código da jurisdição da carteira e pela data de vigência. A versão mais recente aplicável é preservada no evento e em cada processo.

Se nenhuma regra estiver cadastrada, o evento é rejeitado. A EP06 não cria valores provisórios para prazos, confirmações ou penalidades.

## Processos e valores

Cada item de `plan_beneficiaries` origina exatamente um `succession_case`. O processo preserva:

- evento, plano e regra aplicados;
- item da distribuição que originou a parcela;
- fotografia JSONB da alocação;
- valor monetário destinado ao beneficiário;
- estado e versão do processo.

As parcelas usam `BigDecimal` e duas casas decimais. O resíduo de arredondamento é atribuído deterministicamente ao último processo, garantindo que a soma das parcelas corresponda exatamente ao patrimônio fotografado.

## Permissões

- Beneficiário: consulta apenas processos originados de sua própria indicação.
- Analista e executor: consultam apenas processos aos quais foram atribuídos.
- Analista: pode atribuir analistas ou executores ativos da mesma sessão.
- Notificação: somente o destinatário pode consultar ou marcar como lida.

## Estados

Os processos começam em `AWAITING_DOCUMENTS`. O catálogo de estados impede saltos para etapas futuras e será utilizado pelas próximas issues conforme documentos, confirmações, contestações, revisão e operações forem implementados.

## Linha do tempo

A linha do tempo inicial é derivada dos registros existentes, sem criar uma entidade adicional nem antecipar a auditoria da EP12:

- evento comunicado;
- processo individual criado;
- notificação enviada;
- estado atual.

As próximas etapas acrescentarão seus próprios registros de domínio à mesma visão.

# Fronteira entre sucessão (D6) e transferências (D9)

O Legatum mantém a execução demonstrativa local do D6. Esse caminho **não é blockchain**. O módulo `d9/` contém um token fictício com regras on-chain e um gateway de rede de teste; o caminho regulado só é ativado quando contrato, carteira operadora e gateway estiverem configurados e verificados.

## Decisões de negócio aprovadas para o D6

- Para estrutura e beneficiário em países diferentes, cada requisito usa a exigência mais rígida: documentos, confirmações, prazo de contestação, revisão humana, parecer fiscal, penalidade fictícia e maioridade. O processo guarda um retrato dessas regras ao ser aberto.
- A maioridade demonstrativa é de 18 anos no Brasil e 21 na França e Alemanha. A idade é configurada por versão da regra. Um beneficiário menor não pode solicitar portabilidade nem resgate.
- Os países, valores e regras são fictícios; não representam direito sucessório, penalidades ou cotação reais.

## Contrato de integração implementado

### Fronteira preparada no D6

A migração V23 cria uma intenção de transferência por processo de beneficiário.
Após solicitação e autorização, somente o operador pode chamar
`POST /api/demo/families/{familyId}/operation/d9/prepare?beneficiaryId=...`.
Para portabilidade, o corpo contém `recipientWallet`, um endereço público
aprovado previamente no D9. Para resgate, o campo é omitido.
O endpoint verifica novamente a elegibilidade, a parcela disponível e a
autorização. Repetir a chamada devolve o mesmo identificador técnico. A
consulta `GET /api/demo/families/{familyId}/operation/d9/intent?beneficiaryId=...`
mostra a intenção ao operador. Uma intenção preparada bloqueia o botão antigo
de execução local daquele processo, impedindo um caminho alternativo de débito.

A intenção registra apenas identificadores técnicos, tipo, valor, moeda, países
e identificadores das versões fictícias aplicadas. Não contém nome, data de
nascimento, documento nem justificativa. Seu estado inicial é `PREPARED`; o
esquema permite `SUBMITTED`, `BLOCKED`, `RECONCILIATION_REQUIRED` e `CONFIRMED`.
`BLOCKED` exige código e motivo; `CONFIRMED` exige referência de transação.
A mera preparação não debita o valor nem afirma uma transferência on-chain.

`POST /api/demo/families/{familyId}/operation/d9/settle?beneficiaryId=...`
envia a intenção ao gateway e depois concilia a mesma referência. O gateway
consulta o evento e o recibo on-chain, compara identificador, tipo, carteiras e
valor, e só então responde `CONFIRMED`. O D6 só marca `EXECUTED` e debita nessa
resposta. `PENDING`, indisponibilidade, rejeição e divergência não debitam.
O mesmo identificador técnico é reutilizado em repetição. Quando o gateway está
configurado, o endpoint antigo de execução local fica bloqueado para todos os
processos, inclusive por chamada direta à API.

O gateway requer URL HTTPS (ou loopback local) e token de serviço fora do
repositório. Não há endpoint público que aceite uma confirmação arbitrária.
As permissões são checadas no servidor em cada chamada, conforme a
[referência de autorização OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html).
O histórico registra código de bloqueio e referência técnica, sem credenciais
nem dados pessoais, conforme a
[referência de logging OWASP](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html).

O contrato em `d9/contracts/LegatumRegulatedToken.sol` valida carteira
aprovada, carência, limite de concentração e par de jurisdições em `_update`,
que também cobre `transfer` e `transferFrom`. O identificador da operação
impede liquidação duplicada. O resgate registra uma queima; pagamento fiduciário
continua fora do contrato. Veja `d9/README.md` para implantação e variáveis.

**Estado de implantação:** o contrato foi compilado e testado em EVM local.
Ainda são necessários RPC, carteira com saldo de teste, implantação e links do
explorador para validar a execução em rede pública de teste. Nenhuma transação
de teste externa é afirmada como concluída aqui.

1. O D6 conclui documentos, confirmações independentes, contestação, análise e autorização. Uma solicitação ainda não transfere ativos.
2. O D6 envia ao D9 somente identificador técnico da operação, endereço de carteira aprovado e parâmetros mínimos da transferência. Nome, nascimento, documentos, justificativas e outros dados pessoais ficam fora da cadeia.
3. O D9 verifica **em cada caminho de transferência** as quatro regras mínimas do edital: carteiras aprovadas, carência, concentração e jurisdição. Uma falha retorna código e motivo compreensível em português, com ação possível para o usuário.
4. A liquidação só é registrada no D6 após confirmação observável na rede. A referência da transação, a regra aplicada e o resultado entram no histórico. Falha ou bloqueio não debitam a parcela. Reenvio da mesma operação usa chave de idempotência.

O mercado secundário do D9 é um cenário fictício de **câmbio de moedas tokenizadas**, separado do produto de investimento sucessório. Oferta, proposta, aceite e liquidação exigem as mesmas validações de carteira e transferência. A regra de preço deve mostrar cotação de tela, spread e eventual penalidade em uma conta numérica aberta. Esses parâmetros ainda não foram aprovados; nenhum valor deve ser presumido.

## Provas de implantação pendentes

- Contrato em rede de teste e links do explorador para operação aceita e tentativa bloqueada.
- Testes de cada regra, de todas as rotas de transferência, de concorrência, repetição e reversão/reconciliação.
- Demonstração de que a carteira aprovada é apenas um endereço e um estado de aprovação na cadeia, sem dados pessoais.
- Histórico do mercado com oferta, proposta, aceite e liquidação; mensagens de bloqueio em português.
- Se a meta for o nível difícil do D9: atualização segura das regras, fuzzing/invariantes e prova de lastro com pausa de emissão. Nada disso é afirmado como implementado no D6.

Tarefas de acompanhamento: [comunicação e exceções](https://github.com/KaykAmaral/Legatum/issues/30), [regras entre países](https://github.com/KaykAmaral/Legatum/issues/31) e [integração D6/D9](https://github.com/KaykAmaral/Legatum/issues/32).

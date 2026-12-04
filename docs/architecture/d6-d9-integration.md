# Fronteira entre sucessão (D6) e transferências (D9)

O Legatum demonstra o fluxo sucessório do D6 em banco de dados convencional. A execução atual do operador e o débito demonstrativo **não são transações em blockchain**. O D9 pede um contrato em rede de teste, com regras aplicadas no próprio ativo e transações observáveis no explorador; essa entrega precisa ser implementada e verificada separadamente.

## Decisões de negócio aprovadas para o D6

- Para estrutura e beneficiário em países diferentes, cada requisito usa a exigência mais rígida: documentos, confirmações, prazo de contestação, revisão humana, parecer fiscal, penalidade fictícia e maioridade. O processo guarda um retrato dessas regras ao ser aberto.
- A maioridade demonstrativa é de 18 anos no Brasil e 21 na França e Alemanha. A idade é configurada por versão da regra. Um beneficiário menor não pode solicitar portabilidade nem resgate.
- Os países, valores e regras são fictícios; não representam direito sucessório, penalidades ou cotação reais.

## Contrato de integração proposto

1. O D6 conclui documentos, confirmações independentes, contestação, análise e autorização. Uma solicitação ainda não transfere ativos.
2. O D6 envia ao D9 somente identificador técnico da operação, endereço de carteira aprovado e parâmetros mínimos da transferência. Nome, nascimento, documentos, justificativas e outros dados pessoais ficam fora da cadeia.
3. O D9 verifica **em cada caminho de transferência** as quatro regras mínimas do edital: carteiras aprovadas, carência, concentração e jurisdição. Uma falha retorna código e motivo compreensível em português, com ação possível para o usuário.
4. A liquidação só é registrada no D6 após confirmação observável na rede. A referência da transação, a regra aplicada e o resultado entram no histórico. Falha ou bloqueio não debitam a parcela. Reenvio da mesma operação usa chave de idempotência.

O mercado secundário do D9 é um cenário fictício de **câmbio de moedas tokenizadas**, separado do produto de investimento sucessório. Oferta, proposta, aceite e liquidação exigem as mesmas validações de carteira e transferência. A regra de preço deve mostrar cotação de tela, spread e eventual penalidade em uma conta numérica aberta. Esses parâmetros ainda não foram aprovados; nenhum valor deve ser presumido.

## Provas necessárias antes de chamar a integração de concluída

- Contrato em rede de teste e links do explorador para operação aceita e tentativa bloqueada.
- Testes de cada regra, de todas as rotas de transferência, de concorrência, repetição e reversão/reconciliação.
- Demonstração de que a carteira aprovada é apenas um endereço e um estado de aprovação na cadeia, sem dados pessoais.
- Histórico do mercado com oferta, proposta, aceite e liquidação; mensagens de bloqueio em português.
- Se a meta for o nível difícil do D9: atualização segura das regras, fuzzing/invariantes e prova de lastro com pausa de emissão. Nada disso é afirmado como implementado no D6.

Tarefas de acompanhamento: [comunicação e exceções](https://github.com/KaykAmaral/Legatum/issues/30), [regras entre países](https://github.com/KaykAmaral/Legatum/issues/31) e [integração D6/D9](https://github.com/KaykAmaral/Legatum/issues/32).

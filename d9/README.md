# D9: token regulado fictício

Este módulo implementa um token ERC-20 demonstrativo para rede EVM de teste.
As quatro regras são verificadas em `_update`, inclusive em `transfer`,
`transferFrom` e na operação sucessória: carteira aprovada, carência,
concentração por destinatário e par de jurisdições permitido. O operador pode
registrar uma operação sucessória ou queimar tokens para o lado on-chain de um
resgate. O identificador técnico impede repetição. O contrato não registra
nomes, documentos ou outros dados pessoais.

`pnpm install --frozen-lockfile`, `pnpm build` e `pnpm test` compilam e testam
em uma EVM local. Para implantar em Sepolia, configure `SEPOLIA_RPC_URL` e
`SEPOLIA_PRIVATE_KEY` em variáveis de ambiente fora do repositório e execute:

```sh
pnpm hardhat ignition deploy ignition/modules/LegatumRegulatedToken.ts --network sepolia
```

O administrador deve configurar as carteiras, limites e pares de jurisdição,
registrar os tokens de lastro fictício e anotar o endereço do contrato e o bloco
de implantação. Não use chaves de produção. A carteira operadora precisa de
saldo de teste para pagar gás. O gateway só inicia se o ID da rede coincidir
com o RPC.

O gateway usa `D9_RPC_URL`, `D9_PRIVATE_KEY`, `D9_TOKEN_ADDRESS`,
`D9_CUSTODY_WALLET`, `D9_CHAIN_ID`, `D9_DEPLOYMENT_BLOCK`, `D9_CURRENCY` e
`D9_API_TOKEN`. Ele escuta em `127.0.0.1:8787`; para acesso remoto, coloque-o
atrás de HTTPS e configure no backend `D9_GATEWAY_URL` e `D9_GATEWAY_TOKEN`
com o mesmo token. `pnpm gateway` inicia o processo após `pnpm build`.

O gateway só envia identificador técnico, tipo, valor, moeda, países e endereço
de carteira. A resposta `PENDING` não debita o D6. O gateway confere o evento e o recibo da rede; o D6 recebe a confirmação
autenticada antes de marcar `CONFIRMED` e debitar.
Bloqueios retornam um motivo em português. O resgate queima tokens; pagamento
em moeda fiduciária não é executado por este contrato.

O mercado secundário de câmbio, cotação, spread e custo econômico dependem de
parâmetros próprios do D9 e não fazem parte deste contrato sucessório.

## Verificação local

Em terminais separados, execute `pnpm hardhat node --port 8547` e
`pnpm hardhat run scripts/local-smoke.ts --network localhost`.
O script implanta o contrato e exercita uma liquidação válida, a conciliação
e um bloqueio por carteira não aprovada. Essa verificação local não gera
endereço nem transação pública na Sepolia.

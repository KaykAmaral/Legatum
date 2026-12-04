# Confirmações independentes

## Escopo

A EP08 registra declarações textuais fictícias de pessoas com o papel
`CONFIRMER`. A confirmação se refere ao conjunto exato de evidências aprovadas
no processo, identificado por um SHA-256 calculado no servidor.

O hash do conjunto é construído a partir dos tipos e hashes documentais,
ordenados de forma determinística. A declaração e os conteúdos documentais não
são incluídos em logs ou na linha do tempo.

## Autorização e segregação

- somente usuários ativos com papel `CONFIRMER` podem confirmar;
- o usuário deve pertencer à mesma sessão demonstrativa do processo;
- o comunicante do evento e o beneficiário do processo não podem confirmar;
- beneficiários, analistas e operadores não são contados como confirmadores;
- cada usuário pode confirmar uma única vez o mesmo conjunto documental.

Beneficiários consultam somente o progresso do próprio processo. Analistas
precisam estar atribuídos ao processo. Confirmadores da sessão podem consultar o
progresso necessário para realizar a confirmação, sem acesso ao conteúdo das
evidências.

## Contagem e concorrência

A quantidade necessária vem de `jurisdiction_rules.required_confirmations`. O
serviço nunca usa um número fixo de confirmações.

A linha do processo é bloqueada durante cada confirmação. Assim, requisições
simultâneas são serializadas: a segunda transação observa a confirmação já
concluída pela primeira, sem perder contagens e sem executar duas transições.
A restrição única existente em `confirmations` impede duplicidade da mesma
pessoa para o mesmo conjunto documental.

Quando a contagem de pessoas distintas atinge o requisito da regra, o processo
avança de `AWAITING_CONFIRMATIONS` para `CONTESTATION_PERIOD`.

## Endpoints

- `POST /api/succession-cases/{caseId}/confirmations`
- `GET /api/succession-cases/{caseId}/confirmations`

## Demonstração

A sessão pública possui dois usuários do perfil confirmador, necessários para o
limite mínimo de duas pessoas distintas:

- `confirmador@legatum.demo`
- `confirmador2@legatum.demo`
- `confirmador3@legatum.demo`

Ambos usam a senha fictícia pública `legatum-demo`.

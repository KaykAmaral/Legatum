# Verificação documental

## Escopo

A EP07 recebe somente evidências textuais fictícias. Não há upload de arquivo,
integração com cartórios ou decisão jurídica automatizada.

Os tipos aceitos são `DEATH_NOTIFICATION`, `IDENTITY_PROOF` e
`RELATIONSHIP_PROOF`. O conteúdo exato recebido é preservado e identificado por
SHA-256 em hexadecimal minúsculo.

## Separação de decisões

A revisão da evidência altera exclusivamente `authenticityStatus`. Os campos
`eligibilityStatus` e `operationalAuthorizationStatus` permanecem
`NOT_EVALUATED`. Elegibilidade e autorização operacional pertencem a etapas
posteriores do fluxo e não são inferidas pela aprovação documental.

O processo muda de `AWAITING_DOCUMENTS` para `DOCUMENT_REVIEW` após receber um
exemplar ativo de cada tipo. Somente depois da aprovação de todos os documentos exigidos ele
avança para `AWAITING_CONFIRMATIONS`.

## Autorização e privacidade

- o beneficiário pode enviar e consultar evidências apenas no próprio processo;
- somente o analista atribuído pode consultar e revisar evidências do processo;
- operadores não recebem acesso ao conteúdo documental;
- uma rejeição exige justificativa e permite uma nova versão do mesmo tipo, sem
  apagar o histórico;
- apenas uma evidência pendente ou aprovada de cada tipo pode existir por
  processo.

Os logs de segurança registram identificadores, tipo e decisão. Conteúdo e hash
documental não são registrados. A linha do tempo também expõe somente tipo e
resultado da revisão.

## Endpoints

- `POST /api/succession-cases/{caseId}/evidences`
- `GET /api/succession-cases/{caseId}/evidences`
- `POST /api/succession-cases/{caseId}/evidences/{evidenceId}/review`

## Quantidade por jurisdição na demonstração

Brasil exige cinco documentos por beneficiário, França três e Alemanha dois. A exigência é fixada na abertura do processo. Processos anteriores à migração V18 conservam os três documentos originais. O analista marca decisões por item e envia o conjunto com justificativa. O beneficiário pode reenviar um item rejeitado. O envio cria apenas registros textuais fictícios.

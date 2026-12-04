# Matriz de rastreabilidade — desafio D-6

Esta matriz relaciona os entregáveis do desafio à implementação e à principal
evidência existente. Ela não amplia o escopo aprovado.

| Exigência | Implementação | Evidência principal | Estado |
| --- | --- | --- | --- |
| Cadastro de beneficiários | Planos e alocações versionados | `SuccessionPlanServiceIntegrationTest` e `architecture/beneficiary-versioning.md` | Implementado na API |
| Alteração com histórico | Versões ACTIVE, SUPERSEDED e REVOKED | EP05 e teste de planos | Implementado na API |
| Comunicação do evento | Evento, fotografia patrimonial, casos e notificações; aviso interno, ciência e contato na demonstração | `SuccessionServiceIntegrationTest`, `DemoWorkflowIntegrationTest` e EP06 | Implementado na API e na demonstração |
| Verificação do beneficiário | Evidências textuais fictícias e decisão atribuída | EP07 e `architecture/document-verification.md` | Implementado na API |
| Múltiplas jurisdições | Regras A e B da API e jornada interativa A/B/C | `JurisdictionServiceIntegrationTest`, `DemoWorkflowIntegrationTest` e EP09 | Implementado |
| Parecer justificado | Condições, impedimentos e versão da regra | EP09 e `architecture/jurisdiction-engine.md` | Implementado na API |
| Portabilidade | Operação solicitada, autorizada e executada separadamente | `OperationServiceIntegrationTest` e EP11 | Implementado na API |
| Resgate | Valor bruto, penalidade versionada e valor líquido | `OperationServiceIntegrationTest` e EP11 | Implementado na API |
| Trilha de auditoria | Eventos encadeados por SHA-256 e verificação por sessão | `AuditServiceIntegrationTest` e EP12 | Implementado |
| Três famílias de países diferentes | Famílias Almeida, Moreau e Schneider, regras A, B e C | EP13 e fluxo interativo da demo | Demonstrável no navegador |
| Uso sem instalação e sem cadastro | Seleção pública de família e perfil | Demo Vercel e EP13 | Demonstrável no navegador |

## Cobertura complementar

- Autorização, vínculos e isolamento: `AuthenticationIntegrationTest` e
  `AuthorizationPolicyTest`.
- Concorrência de confirmações e execução única:
  `ConfirmationServiceIntegrationTest` e `OperationServiceIntegrationTest`.
- Contestações e bloqueios: `ContestationServiceIntegrationTest`.
- Integridade e relatório: `AuditServiceIntegrationTest`.
- Navegação completa no navegador: `pnpm test:e2e`.
- Compilação e análise do frontend: `pnpm run build` e `pnpm run lint`.

Consulte [EP14](EP14.md) para a matriz RN01–RN26 e os resultados registrados.
Os controles disponíveis somente pela API não devem ser descritos como fluxos
completos de interface.

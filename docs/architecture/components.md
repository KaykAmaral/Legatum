# Componentes e relações entre classes

Revisão baseada no código em 4 de dezembro de 2026. O backend é um monólito modular por funcionalidade. Os diagramas mostram dependências de campos injetados, não herança nem relações ORM.

Controllers recebem HTTP e delegam aos serviços. Serviços coordenam validações e operações. Repositories usam SQL com `JdbcTemplate`. Embora Spring Data JPA esteja nas dependências, não se deve interpretar este projeto como um conjunto de entidades JPA relacionadas automaticamente. Requests e Views transportam dados da API; enums descrevem papéis, decisões e estados.

## Jornada interativa

```mermaid
classDiagram
    AuthController --> DemoSessionService : utiliza
    DemoSessionService --> JdbcTemplate : utiliza
    DemoSessionService --> DemoJurisdictionCatalog : utiliza
    DemoWorkflowController --> DemoWorkflowService : utiliza
    DemoQueueController --> DemoWorkflowService : utiliza
    DemoWorkflowService --> JdbcTemplate : utiliza
    DemoWorkflowService --> AuthorizationPolicy : utiliza
    DemoWorkflowService --> AuditService : utiliza
    DemoWorkflowService --> DemoJurisdictionCatalog : utiliza
    DemoWorkflowService --> D9GatewayClient : utiliza
    CustomDemoFamilyController --> CustomDemoFamilyService : utiliza
    CustomDemoFamilyService --> JdbcTemplate : utiliza
    CustomDemoFamilyService --> AuthorizationPolicy : utiliza
    CustomDemoFamilyService --> DemoJurisdictionCatalog : utiliza
    DemoJurisdictionCatalog --> JdbcTemplate : utiliza
```

## Núcleo sucessório

```mermaid
classDiagram
    SuccessionController --> SuccessionService : utiliza
    SuccessionController --> EvidenceService : utiliza
    SuccessionController --> ConfirmationService : utiliza
    SuccessionController --> JurisdictionService : utiliza
    SuccessionController --> ContestationService : utiliza
    SuccessionController --> OperationService : utiliza
    SuccessionService --> SuccessionRepository : utiliza
    SuccessionService --> NotificationRepository : utiliza
    SuccessionService --> ConfirmationRepository : utiliza
    SuccessionService --> JurisdictionRepository : utiliza
    SuccessionService --> ContestationRepository : utiliza
    SuccessionService --> OperationRepository : utiliza
    SuccessionService --> PortfolioCommandService : utiliza
    SuccessionService --> AuthorizationPolicy : utiliza
    SuccessionService --> AuditService : utiliza
    EvidenceService --> SuccessionRepository : utiliza
    EvidenceService --> SuccessionService : utiliza
    EvidenceService --> AuthorizationPolicy : utiliza
    EvidenceService --> AuditService : utiliza
    ConfirmationService --> ConfirmationRepository : utiliza
    ConfirmationService --> SuccessionRepository : utiliza
    ConfirmationService --> AuthorizationPolicy : utiliza
    ConfirmationService --> AuditService : utiliza
    JurisdictionService --> JurisdictionRepository : utiliza
    JurisdictionService --> SuccessionRepository : utiliza
    JurisdictionService --> SuccessionService : utiliza
    JurisdictionService --> AuthorizationPolicy : utiliza
    JurisdictionService --> AuditService : utiliza
    ContestationService --> ContestationRepository : utiliza
    ContestationService --> AuthorizationPolicy : utiliza
    ContestationService --> AuditService : utiliza
    OperationService --> OperationRepository : utiliza
    OperationService --> SuccessionRepository : utiliza
    OperationService --> SuccessionService : utiliza
    OperationService --> AuthorizationPolicy : utiliza
    OperationService --> AuditService : utiliza
```

## Patrimônio, planos e auditoria

```mermaid
classDiagram
    PortfolioController --> PortfolioQueryService : utiliza
    PortfolioQueryService --> PortfolioReadRepository : utiliza
    PortfolioQueryService --> AuthorizationPolicy : utiliza
    PortfolioCommandService --> PortfolioReadRepository : utiliza
    PortfolioCommandService --> PortfolioQueryService : utiliza
    PortfolioCommandService --> PortfolioMutationGuard : utiliza
    PortfolioMutationGuard --> PortfolioReadRepository : utiliza
    PortfolioMutationGuard --> AuthorizationPolicy : utiliza
    SuccessionPlanController --> SuccessionPlanService : utiliza
    SuccessionPlanService --> SuccessionPlanRepository : utiliza
    SuccessionPlanService --> PortfolioQueryService : utiliza
    SuccessionPlanService --> PortfolioMutationGuard : utiliza
    AuditController --> AuditQueryService : utiliza
    AuditQueryService --> AuditService : utiliza
    AuditQueryService --> SuccessionService : utiliza
    AuditQueryService --> AuthorizationPolicy : utiliza
    AuditService --> AuditRepository : utiliza
    NotificationController --> NotificationService : utiliza
    NotificationService --> NotificationRepository : utiliza
```


## Interface e navegação

`frontend/src/main.tsx` monta a aplicação. `App.tsx` concentra os componentes, os tipos e o estado de navegação: página inicial, seleção/criação de família, seleção de perfil e painel. A criação de família possui etapas de investidor, investimento/localidade e beneficiários.

`Dashboard` mantém a seção atual, o estado recebido da API e os editores. `Evidences`, `History` e `Beneficiaries` apresentam dados específicos; a disponibilidade das seções depende do papel. `index.css` reúne a identidade visual e os estilos responsivos. As imagens ficam em `src/assets/`.

As chamadas usam `fetch`, cookies e token CSRF nas alterações. O estado retornado pela API atualiza o painel. O armazenamento local auxilia a retomada da seleção; a autorização e a persistência permanecem no backend. A navegação é controlada por estado React; não há dependência de React Router no manifesto.

## Limites entre módulos

`DemoWorkflowService` concentra boa parte da orquestração da demonstração e acessa o banco diretamente. O núcleo sucessório separa serviços e repositórios por responsabilidade. Essa diferença é parte da implementação atual, não uma promessa de arquitetura uniforme.

`D9GatewayClient` é a fronteira HTTP opcional com o gateway. Contrato, gateway e testes ficam em `d9/`; não fazem parte do processo Java. A disponibilidade pública da rede de teste não é comprovada apenas pela presença desses arquivos.

Fontes: [classes Java](../../backend/src/main/java/com/legatum/), [interface](../../frontend/src/App.tsx), [integração D9](d6-d9-integration.md).

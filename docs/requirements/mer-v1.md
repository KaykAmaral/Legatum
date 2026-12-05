# Modelo de dados do Legatum

Revisado em 4 de dezembro de 2026 a partir das migrações V1–V23. O nome deste arquivo foi preservado para manter os links existentes. O esquema atual contém 26 tabelas de aplicação; a tabela de controle do Flyway não entra nessa contagem.

## Visão relacional do núcleo

```mermaid
erDiagram
    demo_sessions ||--o{ users : isola
    users ||--o{ portfolios : investidor
    portfolios ||--o{ assets : contem
    portfolios ||--o{ succession_plans : versiona
    succession_plans ||--o{ plan_beneficiaries : distribui
    users ||--o{ plan_beneficiaries : beneficiario
    portfolios ||--o| succession_events : evento
    succession_events ||--o{ succession_cases : parcelas
    plan_beneficiaries ||--o{ succession_cases : origina
    jurisdiction_rules ||--o{ succession_events : regra
    jurisdiction_rules ||--o{ succession_cases : regra
    succession_cases ||--o{ case_assignments : responsaveis
    succession_cases ||--o{ evidences : documentos
    succession_cases ||--o{ confirmations : confirmacoes
    succession_cases ||--o{ contestations : contestacoes
    succession_cases ||--o{ analyst_reviews : pareceres
    succession_cases ||--o| operations : operacao
```

As relações acima resumem o núcleo; não representam todas as chaves estrangeiras. Usuários também são autores, revisores e executores. Notificações e auditoria registram a comunicação e os acontecimentos. As chaves compostas incluem `session_id` para impedir referências entre visitantes.

## Persistência da demonstração e D9

```mermaid
erDiagram
    portfolios ||--o{ demo_workflows : jornada
    demo_workflows ||--o{ demo_documents : evidencias
    demo_workflows ||--o{ demo_activity_history : historico
    demo_workflows ||--o| demo_custom_families : cadastro
    demo_custom_families ||--o{ demo_family_beneficiaries : participantes
    portfolios ||--o{ demo_beneficiary_cases : parcelas
    users ||--o{ demo_beneficiary_cases : beneficiario
    demo_beneficiary_cases ||--o{ demo_case_confirmations : confirma
    demo_beneficiary_cases ||--o| d9_transfer_intents : transferencia
    jurisdiction_rules ||--o{ demo_beneficiary_cases : regras_preservadas
    jurisdiction_rules ||--o{ d9_transfer_intents : regras_aplicadas
```

`demo_country_jurisdictions` associa país, moeda e código da regra no catálogo. Essa associação é resolvida pelo serviço e pelos gatilhos; não é uma chave estrangeira para uma versão específica. Cada processo preserva as versões das regras da estrutura e do beneficiário e as exigências combinadas. `demo_documents` também identifica o beneficiário; a relação com o processo individual usa os identificadores da jornada, não uma FK direta para `demo_beneficiary_cases`.

Há dois modelos de fluxo no código: o núcleo `succession_*` e a jornada interativa `demo_*`. Eles compartilham usuários, carteiras, planos e regras, mas seus estados não devem ser tratados como uma única tabela ou API. A interface usa principalmente `/api/demo/families/...`.

## Tipos e integridade

- UUID identifica as entidades principais; tabelas de associação e de demonstração também usam chaves compostas. O catálogo de países usa o código do país.
- Valores monetários usam `NUMERIC(19,2)`; quantidade e preço de ativos usam `NUMERIC(19,8)`; percentuais usam `NUMERIC(7,4)`.
- Datas usam `TIMESTAMPTZ`. O relógio simulado do processo é distinto da expiração da visita.
- JSONB armazena fotografias patrimoniais, resultados e configuração de regras. Não substitui todas as relações normalizadas.
- Índice parcial permite apenas um plano ativo por carteira; versões anteriores permanecem no histórico.
- Restrições de unicidade protegem confirmações, documentos ativos e operações. A soma de 100% é também validada pelos serviços.
- `d9_transfer_intents` preserva estado, valor, regras e referência da transação; confirmação exige referência e bloqueio exige motivo.
- Auditoria encadeada por SHA-256 não equivale a blockchain nem torna o banco imutável contra seu administrador.

## Inventário completo e origem

| Tabela | Migração de criação |
| --- | --- |
| `demo_sessions` | `V1__create_core_tables.sql` |
| `users` | `V1__create_core_tables.sql` |
| `portfolios` | `V1__create_core_tables.sql` |
| `assets` | `V1__create_core_tables.sql` |
| `succession_plans` | `V1__create_core_tables.sql` |
| `plan_beneficiaries` | `V1__create_core_tables.sql` |
| `jurisdiction_rules` | `V1__create_core_tables.sql` |
| `succession_events` | `V2__create_succession_tables.sql` |
| `succession_cases` | `V2__create_succession_tables.sql` |
| `case_assignments` | `V2__create_succession_tables.sql` |
| `notifications` | `V2__create_succession_tables.sql` |
| `evidences` | `V2__create_succession_tables.sql` |
| `confirmations` | `V2__create_succession_tables.sql` |
| `contestations` | `V2__create_succession_tables.sql` |
| `analyst_reviews` | `V2__create_succession_tables.sql` |
| `operations` | `V3__create_operations_and_audit_tables.sql` |
| `audit_events` | `V3__create_operations_and_audit_tables.sql` |
| `demo_workflows` | `V11__interactive_demo_workflows.sql` |
| `demo_documents` | `V11__interactive_demo_workflows.sql` |
| `demo_activity_history` | `V13__demo_activity_history.sql` |
| `demo_custom_families` | `V14__custom_demo_family_foundation.sql` |
| `demo_family_beneficiaries` | `V14__custom_demo_family_foundation.sql` |
| `demo_beneficiary_cases` | `V16__individual_demo_journeys.sql` |
| `demo_case_confirmations` | `V16__individual_demo_journeys.sql` |
| `demo_country_jurisdictions` | `V22__configurable_demo_jurisdictions.sql` |
| `d9_transfer_intents` | `V23__d9_transfer_boundary.sql` |

## Evolução do esquema

V1–V3 criam o núcleo; V4–V10 acrescentam autenticação, regras e proteções; V11–V17 introduzem jornadas interativas, famílias personalizadas, processos individuais e expiração; V18–V21 acrescentam requisitos, confirmadores, regras entre países e comunicação/exceções; V22 adiciona catálogo configurável e fotografias das regras; V23 cria as intenções D9.

As regras A e B são inseridas em V7 e a regra C em V11. Portanto, a afirmação antiga de que os parâmetros estavam indefinidos não descreve o estado atual. Consulte sempre as migrações posteriores à criação de cada tabela para suas colunas e restrições finais.

Fonte executável: [migrações Flyway](../../backend/src/main/resources/db/migration/). Os diagramas são visões resumidas, não um DDL alternativo.

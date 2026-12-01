# MER v1 aprovado

Este documento consolida as decisões recuperadas e aprovadas para a primeira versão do modelo relacional do Legatum. As migrations Flyway são a fonte executável do esquema.

## Entidades

O modelo contém 17 entidades:

1. `demo_sessions`
2. `users`
3. `case_assignments`
4. `portfolios`
5. `assets`
6. `succession_plans`
7. `plan_beneficiaries`
8. `succession_events`
9. `succession_cases`
10. `notifications`
11. `evidences`
12. `confirmations`
13. `contestations`
14. `analyst_reviews`
15. `jurisdiction_rules`
16. `operations`
17. `audit_events`

## Decisões estruturais

- UUID em todas as entidades.
- Um papel por usuário.
- Isolamento demonstrativo por `session_id`, com referências compostas nas relações entre dados de sessão.
- Fotografia patrimonial e de autorização preservada em JSONB apenas onde a estrutura varia ou precisa ser imutável.
- Valores monetários em `NUMERIC(19,2)` e datas de negócio em `TIMESTAMPTZ`.
- No máximo uma operação por processo sucessório.
- Separação entre solicitante e executor quando uma operação é executada.
- Cadeia de auditoria ordenada por sessão, com hashes SHA-256 em hexadecimal.

## Distribuição das migrations

- `V1__create_core_tables.sql`: sessão, usuários, patrimônio, planejamento e regras jurisdicionais.
- `V2__create_succession_tables.sql`: evento sucessório, processo, participantes e evidências.
- `V3__create_operations_and_audit_tables.sql`: operações e auditoria.

## Parâmetros ainda não definidos

As migrations não inserem regras jurisdicionais de exemplo. Prazos, multas e demais valores das jurisdições A/B serão cadastrados somente quando esses parâmetros forem aprovados; nenhum valor provisório foi inventado.

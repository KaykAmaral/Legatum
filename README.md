# Legatum

Base estrutural do desafio D6 — Cartório digital, Hacklab Glina.

O projeto está em implementação incremental conforme o backlog. A base inicial do frontend foi preparada na EP01; funcionalidades de negócio, migrations e pipelines pertencem às issues correspondentes.

## Organização

- `frontend/`: React, TypeScript, Vite e Tailwind CSS.
- `backend/src/main/java/com/legatum/`: monólito modular por funcionalidade.
- `backend/src/main/resources/db/migration/`: futuras migrations Flyway.
- `backend/src/test/`: futuros testes.
- `infra/`: futura infraestrutura Docker.
- `docs/{requirements,architecture,references,validation}/`: documentação.
- `docs/issues/`: 16 issues com tarefas e critérios de aceite.
- `.github/ISSUE_TEMPLATE/`: modelo de tarefa.
- `.github/workflows/`: reserva dos pipelines.

## Decisões

Java 21, Spring Boot, JPA, PostgreSQL, Flyway, Docker e GitHub Actions. Cinco perfis, UUIDs, um papel por usuário, fotografia patrimonial, uma operação por processo, isolamento demonstrativo, JSONB seletivo, auditoria SHA-256 por sessão e IA pós-MVP.

Branches planejadas: desenvolvimento, main e deploy. Promoção automática do mesmo commit validado de main para deploy. Não foram criados branches ou commits nesta preparação.

Os arquivos docker-compose.yml, .env.example, .gitignore e .github/workflows/{ci.yml,promotion.yml,deploy.yml} serão configurados em EP01/EP02. Não foram criados vazios para evitar configurações inválidas.

A árvore raiz e os módulos Java vêm do contexto recuperado do chat Resumo do edital. Subpastas do frontend e dicionário completo do MER não foram recuperados. O guia 06-guia(1).md é apoio; as entregas obrigatórias continuam no enunciado. Parâmetros ausentes não foram inventados.

Consulte [o backlog](docs/issues/README.md).

## Referências prioritárias

Estas são as fontes número 1 de consulta do projeto nos temas correspondentes. Antes de definir requisitos técnicos ou implementar uma task relacionada, consulte primeiro a referência aplicável.

- **Autorização e controle de acesso:** [OWASP Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)
- **Logs, auditoria e proteção de registros:** [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
- **Credenciais verificáveis:** [W3C Verifiable Credentials Data Model](https://www.w3.org/TR/vc-data-model/)

As decisões específicas e os requisitos aprovados do Legatum continuam prevalecendo no escopo do produto. Essas referências devem orientar a implementação sem introduzir funcionalidades ou requisitos não previstos.

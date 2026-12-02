# Legatum

Base estrutural do desafio D6 — Cartório digital, Hacklab Glina.

O projeto está em implementação incremental conforme o backlog. A base inicial do frontend foi preparada na EP01 e a infraestrutura, o banco e os pipelines foram preparados na EP02.

## Experiência visual

A interface segue a identidade Legatum: azul-petróleo, dourado e marfim, títulos em Playfair Display e interface em Inter. A demonstração pública começa pela escolha de uma família fictícia e permite acessar diretamente os perfis de investidor, beneficiário, confirmador, analista e operador, sem cadastro. Cada visitante recebe uma sessão de dados isolada com validade de 24 horas.

Todos os personagens, países, jurisdições, valores, pareceres e operações da demonstração são fictícios.

## Organização

- `frontend/`: React, TypeScript, Vite e Tailwind CSS.
- `backend/src/main/java/com/legatum/`: Spring Boot em monólito modular por funcionalidade.
- `backend/src/main/resources/db/migration/`: migrations Flyway das 17 entidades do MER.
- `backend/src/test/`: futuros testes.
- `docker-compose.yml`: PostgreSQL para desenvolvimento e validação local.
- `infra/`: reserva para infraestrutura adicional de deploy.
- `docs/{requirements,architecture,references,validation}/`: documentação.
- `docs/issues/`: 16 issues com tarefas e critérios de aceite.
- `.github/ISSUE_TEMPLATE/`: modelo de tarefa.
- `.github/workflows/`: CI, promoção de `main` para `deploy` e geração de artefatos.

## Decisões

Java 21, Spring Boot, JPA, PostgreSQL, Flyway, Docker e GitHub Actions. Cinco perfis, UUIDs, um papel por usuário, fotografia patrimonial, uma operação por processo, isolamento demonstrativo, JSONB seletivo, auditoria SHA-256 por sessão e IA pós-MVP.

Branches: desenvolvimento, main e deploy. O mesmo commit validado em `main` é promovido automaticamente para `deploy`.

Os arquivos `docker-compose.yml`, `.env.example`, `.gitignore` e `.github/workflows/{ci.yml,promotion.yml,deploy.yml}` são configurados na EP02. O MER aprovado está consolidado em `docs/requirements/mer-v1.md` e implementado em três migrations.

A árvore raiz, os módulos Java e o MER vêm das decisões aprovadas recuperadas do contexto do projeto. O guia 06-guia(1).md é apoio; as entregas obrigatórias continuam no enunciado. Parâmetros ausentes não são definidos silenciosamente: as premissas fictícias aprovadas ficam registradas neste README.

### Premissas fictícias das jurisdições

Os valores abaixo foram propostos e aprovados em 2 de dezembro de 2026 apenas
para a demonstração. Eles não representam legislação ou orientação jurídica
real.

| Regra | Versão | Vigência inicial | Confirmações | Contestação | Revisão humana | Penalidade de resgate |
| --- | ---: | --- | ---: | ---: | --- | ---: |
| A | 1 | 01/01/2026 00:00 UTC | 2 | 48 horas | Não | 0% |
| B | 1 | 01/01/2026 00:00 UTC | 2 | 72 horas | Obrigatória | 10% |

A avaliação também exige documentação aprovada, ausência de contestação aberta
e encerramento do prazo aplicável. Mudanças futuras devem criar uma nova versão
da regra em vez de alterar retroativamente processos existentes.

Consulte [o backlog](docs/issues/README.md).

## Acesso demonstrativo

O login da banca é intencionalmente público. Selecione na tela um dos cinco perfis fictícios e utilize a senha `legatum-demo`. As contas estão documentadas em [autenticação e autorização](docs/architecture/authentication-authorization.md).

Essas credenciais pertencem exclusivamente à demonstração e não devem ser reutilizadas em outros ambientes. O banco armazena somente o hash BCrypt da senha.

A consulta patrimonial e o modelo de congelamento estão documentados em [patrimônio, histórico e fotografia](docs/architecture/portfolio-snapshots.md).

O histórico de indicações e as regras para novas versões estão documentados em [versionamento de beneficiários](docs/architecture/beneficiary-versioning.md).

O fluxo de comunicação, criação dos processos e notificações está documentado em [eventos e processos sucessórios](docs/architecture/succession-workflow.md).

## Referências prioritárias

Estas são as fontes número 1 de consulta do projeto nos temas correspondentes. Antes de definir requisitos técnicos ou implementar uma task relacionada, consulte primeiro a referência aplicável.

- **Autorização e controle de acesso:** [OWASP Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)
- **Logs, auditoria e proteção de registros:** [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
- **Credenciais verificáveis:** [W3C Verifiable Credentials Data Model](https://www.w3.org/TR/vc-data-model/)

As decisões específicas e os requisitos aprovados do Legatum continuam prevalecendo no escopo do produto. Essas referências devem orientar a implementação sem introduzir funcionalidades ou requisitos não previstos.

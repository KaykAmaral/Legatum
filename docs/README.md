# Documentação do Legatum

Este diretório concentra a documentação técnica detalhada do Legatum. O
`README.md` da raiz é a porta de entrada; os documentos abaixo fornecem as
evidências e decisões necessárias para avaliação e manutenção.

## Para a banca

1. [Manual da demonstração](demo-guide.md)
2. [Matriz de rastreabilidade do desafio D-6](validation/traceability.md)
3. [Testes e validação](validation/EP14.md)
4. [Limitações conhecidas](limitations.md)
5. [Componentes e licenças](references/third-party-licenses.md)
6. [Declaração de uso de IA](references/ai-usage.md)
7. [Texto técnico para a plataforma](submission/technical-documentation.md)

## Requisitos e dados

- [Modelo entidade-relacionamento](requirements/mer-v1.md)
- 20 requisitos funcionais, 26 regras de negócio e 17 requisitos não
  funcionais são rastreados pelas issues e evidências de validação.
- As migrations em `backend/src/main/resources/db/migration/` são a definição
  executável do banco.

## Arquitetura

- [Componentes e diagramas de classes](architecture/components.md)
- [Ferramentas, hospedagem e operação](architecture/hosting.md)

- [Autenticação e autorização](architecture/authentication-authorization.md)
- [CI/CD](architecture/ci-cd.md)
- [Patrimônio e fotografias](architecture/portfolio-snapshots.md)
- [Versionamento de beneficiários](architecture/beneficiary-versioning.md)
- [Eventos e processos sucessórios](architecture/succession-workflow.md)
- [Verificação documental](architecture/document-verification.md)
- [Confirmações independentes](architecture/independent-confirmations.md)
- [Motor de jurisdições](architecture/jurisdiction-engine.md)
- [Fronteira D6/D9](architecture/d6-d9-integration.md)
- [Contestações](architecture/contestations.md)
- [Portabilidade e resgate](architecture/portability-redemption.md)
- [Auditoria verificável](architecture/verifiable-audit.md)

## Planejamento e evidências

- `issues/`: escopo e critérios de aceite das EP01–EP16.
- `validation/`: resultados e evidências registradas por etapa.

As descrições das EP01–EP16 preservam o histórico do planejamento e da validação. Documentos de planejamento não substituem evidências. Quando houver diferença,
o código, os testes executados e os documentos de validação representam o
estado implementado.

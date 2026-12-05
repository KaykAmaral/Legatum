# Legatum

Plataforma demonstrativa de planejamento e execução sucessória internacional,
desenvolvida para o desafio **D-6 — Cartório Digital** do Hacklab Glina 2026.

> Todos os personagens, famílias, países, jurisdições, valores, documentos,
> pareceres e operações apresentados são fictícios. O Legatum não presta
> orientação jurídica ou financeira.

## Problema e proposta

Processos sucessórios internacionais envolvem pessoas, patrimônios, evidências,
regras e profissionais de diferentes jurisdições. A fragmentação dessas etapas
dificulta o acompanhamento e a demonstração de quem decidiu, autorizou ou
executou cada ação.

O Legatum reúne essa jornada em um fluxo demonstrativo rastreável: registra o
patrimônio e os beneficiários, preserva versões, comunica o evento sucessório,
verifica evidências, exige confirmações independentes, aplica regras
jurisdicionais fictícias e separa solicitação, autorização e execução de uma
operação patrimonial.

## Demonstração pública

- Aplicação: [https://legatum-ten.vercel.app/](https://legatum-ten.vercel.app/)
- Repositório: [https://github.com/KaykAmaral/Legatum](https://github.com/KaykAmaral/Legatum)

Não é necessário cadastro. Na página inicial, selecione uma das três famílias
fictícias ou crie outra e depois um dos cinco perfis disponíveis. As credenciais
demonstrativas são inseridas automaticamente pela interface e permanecem
intencionalmente públicas para a avaliação.

Cada visitante recebe uma cópia isolada dos cenários, válida por 24 horas. Veja
o [manual da demonstração](docs/demo-guide.md) antes de avaliar os fluxos.

## Funcionalidades implementadas

- cinco perfis com autorização por papel, vínculo e sessão;
- consulta patrimonial e fotografia imutável do evento;
- planos sucessórios versionados e distribuição exata de 100%;
- processos por beneficiário e parcela, com linha do tempo e notificações;
- evidências textuais fictícias e verificação independente;
- confirmações distintas, segregação de funções e proteção contra duplicação;
- regras jurisdicionais fictícias A, B e C, versionadas e determinísticas;
- contestação com bloqueio da operação afetada;
- portabilidade e resgate simulados por beneficiário, com autorização e execução separadas;
- trilha de auditoria encadeada por SHA-256 e relatório consolidado;
- módulo D9 opcional com contrato regulado e conciliação de transferência em rede de teste, ainda sem implantação pública verificada;
- demonstração responsiva com três famílias iniciais, cadastro de famílias e cinco papéis.

O encadeamento SHA-256 permite verificar continuidade e adulterações na trilha
da sessão. Ele **não é blockchain**, não oferece consenso distribuído e não deve
ser apresentado como tal.

## Tecnologias e arquitetura

| Camada | Tecnologias principais |
| --- | --- |
| Interface | React 19, TypeScript, Vite e Tailwind CSS |
| API | Java 21, Spring Boot, Spring Security, Spring Data JPA e Flyway |
| Dados | PostgreSQL 16, UUID, NUMERIC, TIMESTAMPTZ e JSONB seletivo |
| Entrega | GitHub Actions, Docker, Render, Vercel e Neon |

O backend é um monólito modular organizado por funcionalidade. O PostgreSQL é a
fonte de verdade e suas tabelas são criadas por migrations Flyway. O
frontend consome a API por `/api`; em produção, a Vercel encaminha essas chamadas
ao Render. A branch `main` passa pelo CI e o mesmo commit validado é promovido
para `deploy`.

Mais detalhes estão no [índice da documentação](docs/README.md), no
[MER](docs/requirements/mer-v1.md) e nas decisões em `docs/architecture/`.

## Regras fictícias da demonstração

Os parâmetros abaixo foram aprovados em 2 de dezembro de 2026 exclusivamente
para o protótipo e não representam legislação real.

| Regra | Versão | Vigência inicial | Confirmações | Contestação | Revisão humana | Penalidade de resgate |
| --- | ---: | --- | ---: | ---: | --- | ---: |
| A | 1 | 01/01/2026 00:00 UTC | 2 | 48 horas | Não | 0% |
| B | 1 | 01/01/2026 00:00 UTC | 2 | 72 horas | Obrigatória | 10% |
| C | 1 | 01/01/2026 00:00 UTC | 2 | 96 horas | Obrigatória, com parecer fiscal | 5% |

No fluxo interativo, Brasil, França e Alemanha exigem respectivamente cinco, três e dois registros documentais por beneficiário. As três regras exigem documentação aprovada, ausência de contestação aberta e
encerramento do prazo aplicável. Alterações futuras criam uma nova versão da
regra e não mudam retroativamente processos existentes.

## Como testar

1. Abra a [demonstração pública](https://legatum-ten.vercel.app/).
2. Clique em **Acessar** e escolha uma família fictícia.
3. Entre em cada perfil para comparar as informações e responsabilidades.
4. No perfil do investidor, use os editores separados de patrimônio e distribuição. O editor de patrimônio acrescenta ativos; o resgate da parcela é solicitado pelo beneficiário após as condições do processo.
5. Confirme que **Trocar perfil** preserva a família selecionada.
6. Confirme que **Sair** encerra a sessão autenticada e volta à página inicial.

Os testes automatizados e a rastreabilidade do desafio estão descritos em
[testes e validação](docs/validation/EP14.md) e na
[matriz do D-6](docs/validation/traceability.md).

## Execução local

Pré-requisitos: Java 21, Docker e pnpm 11.

1. Copie `.env.example` para `.env` e substitua os valores de exemplo.
2. Inicie o PostgreSQL com `docker compose up -d database`.
3. No diretório `backend`, execute `./mvnw spring-boot:run`.
4. No diretório `frontend`, execute `pnpm install` e `pnpm dev`.
5. Abra o endereço informado pelo Vite.

Não inclua credenciais reais no repositório. Consulte também os READMEs do
[backend](backend/README.md) e do [frontend](frontend/README.md).

## Limitações do MVP

- a interface permite navegar por visão geral, processos, evidências e
  histórico, mas não executa decisões ou operações patrimoniais reais;
- o avaliador pode avançar o relógio fictício do processo para testar o encerramento do prazo de contestação;
- evidências são somente textos fictícios; não existe upload nem validação de
  documentos reais;
- não há integração com cartórios, instituições financeiras, identidade real,
  assinatura digital, pagamentos ou legislação externa;
- o plano gratuito do Render pode adormecer e tornar o primeiro acesso mais
  lento;
- o assistente de IA da EP16 não faz parte do MVP.

Veja a lista completa e seu impacto em [limitações](docs/limitations.md).

## Documentação

- [Diagramas de classes e componentes](docs/architecture/components.md)
- [Banco de dados e relações](docs/requirements/mer-v1.md)
- [Ferramentas, hospedagem e operação](docs/architecture/hosting.md)

- [Índice técnico](docs/README.md)
- [Manual da demonstração](docs/demo-guide.md)
- [Matriz de rastreabilidade do D-6](docs/validation/traceability.md)
- [Componentes, versões e licenças](docs/references/third-party-licenses.md)
- [Declaração de uso de inteligência artificial](docs/references/ai-usage.md)
- [Texto para a plataforma do Hacklab](docs/submission/technical-documentation.md)
- [Backlog](docs/issues/README.md)

## Uso de Inteligência Artificial

O desenvolvimento do Legatum contou com ChatGPT e OpenAI Codex (OpenAI), e a preparação do vídeo pitch contou com Gemini, Gemini TTS e Google Flow com Veo 3.1 Lite (Google), conforme informado pelo responsável. O Codex participou diretamente da implementação do sistema. A aplicação entregue não utiliza modelos de IA durante a execução. Veja a [declaração completa](docs/references/ai-usage.md), com finalidades, responsabilidades, limites e pendências de verificação.

## Equipe

**Kayk Eduardo Stedano Amaral** — responsável pelo projeto, pelas decisões,
revisões e entrega final.

## Referências prioritárias

- [OWASP Authorization Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)
- [OWASP Logging Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Logging_Cheat_Sheet.html)
- [W3C Verifiable Credentials Data Model](https://www.w3.org/TR/vc-data-model/)

Essas fontes orientam autorização, registros e credenciais verificáveis sem
introduzir requisitos fora do escopo aprovado do Legatum.

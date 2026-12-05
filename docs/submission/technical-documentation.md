# Documentação técnica para a plataforma do Hacklab

Este texto é uma versão autossuficiente para apoiar o preenchimento do campo de
documentação técnica da plataforma. Links e limites de caracteres devem ser
conferidos no formulário antes do envio.

## O que a solução faz

O Legatum é uma plataforma demonstrativa de planejamento e execução sucessória
internacional. O investidor registra patrimônio e beneficiários; um evento
sucessório preserva uma fotografia dos ativos e gera processos por parcela. O
fluxo recebe evidências fictícias, confirmações independentes, eventual revisão
humana e contestação. Um motor determinístico aplica regras jurisdicionais
fictícias e, quando todas as condições são satisfeitas, permite simular
portabilidade ou resgate. As ações relevantes são registradas em uma trilha de
auditoria encadeada por SHA-256.

## Como testar

Acesse https://legatum-ten.vercel.app/. Não é necessário cadastro. Clique em
“Acessar”, escolha Família Almeida, Família Moreau ou Família Schneider e depois
selecione um dos cinco perfis: investidor, beneficiário, confirmador, analista
ou operador. Cada família possui pessoas, retratos, quantidade de beneficiários,
regras e valores fictícios próprios. As
credenciais demonstrativas são inseridas automaticamente. Use “Trocar perfil”
para observar a mesma família por outro papel e “Sair” para encerrar a sessão.
Cada visitante recebe dados isolados por 24 horas. O primeiro acesso pode ser
mais lento porque o backend usa um plano gratuito que adormece quando ocioso.

## Arquitetura detalhada

A representação das 26 tabelas e suas relações está no [modelo de dados](../requirements/mer-v1.md). As dependências entre controllers, serviços e repositórios estão nos [diagramas de classes](../architecture/components.md). O [inventário de ferramentas e hospedagem](../architecture/hosting.md) apresenta versões declaradas, provedores e fluxo de publicação.

## Tecnologias

Frontend em React 19, TypeScript, Vite e Tailwind CSS. Backend em Java 21,
Spring Boot, Spring Security, Spring Data JPA e Flyway. Banco PostgreSQL 16.
CI/CD com GitHub Actions e Docker. Frontend hospedado na Vercel, API no Render e
banco no Neon.

## Testes realizados

A suíte do backend valida autenticação, autorização por papel e sessão,
distribuição de 100%, versionamento, isolamento entre visitantes, fotografia
patrimonial, evidências, confirmações independentes e simultâneas, contestações,
regras da jurisdição, revisão humana, prazos, penalidade, revalidação, idempotência,
execução única e integridade da auditoria. O roteiro de validação local e as etapas por perfil estão no manual da demonstração. A publicação de cada revisão depende da promoção para a branch de deploy.

## Limitações

É um MVP com dados e operações fictícios. Os painéis dos cinco perfis permitem
navegar por visão geral, processos, evidências e histórico. A linha do tempo e
as ações por perfil usam um estado persistido e isolado no backend: o investidor
altera patrimônio e percentuais; o beneficiário envia registros demonstrativos
e solicita operações; o confirmador confirma; o analista revisa e decide; e o
operador autoriza e executa. Não há documentos reais, identidade civil,
assinatura digital, pagamentos ou
integração com cartórios, governos e instituições financeiras. As regras A, B e C
não representam legislação. O encadeamento SHA-256 não é blockchain. Serviços
gratuitos podem apresentar inicialização lenta ou indisponibilidade externa.

## Dados fictícios

Famílias, pessoas, vínculos, países, jurisdições, patrimônios, evidências,
pareceres, prazos e operações são inteiramente fictícios e existem somente para
a demonstração. A solução não oferece aconselhamento jurídico ou financeiro.

## Componentes e licenças

As principais dependências são React, Vite e Tailwind (MIT), TypeScript
(Apache-2.0), Spring Boot e Flyway Community (Apache-2.0), Hibernate ORM
(LGPL-2.1-or-later), PostgreSQL JDBC (BSD-2-Clause), PostgreSQL (PostgreSQL
License) e OpenJDK/Temurin (GPL-2.0 com Classpath Exception). A lista detalhada e
as versões estão no repositório em `docs/references/third-party-licenses.md`.
O Hibernate apresenta uma pendência de compatibilidade com a vedação a copyleft
dos itens 9.5 e 13.5 do edital; ela precisa ser esclarecida ou resolvida antes
da submissão.

## Uso de inteligência artificial

ChatGPT e OpenAI Codex, da OpenAI, apoiaram o planejamento, o design e a implementação de partes relevantes do sistema, incluindo código, testes, infraestrutura e documentação. Conforme informado pelo responsável, Gemini, Gemini TTS e Google Flow com Veo 3.1 Lite, da Google, foram usados na análise visual e na preparação de narração e animações do vídeo pitch. O MVP não utiliza modelos de IA em tempo de execução. Finalidades, limites, responsabilidades e conferências pendentes constam na [declaração completa](../references/ai-usage.md).

## Responsável e links

Responsável: Kayk Eduardo Stedano Amaral.

- Aplicação: https://legatum-ten.vercel.app/
- Código e documentação: https://github.com/KaykAmaral/Legatum

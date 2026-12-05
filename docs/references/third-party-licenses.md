# Componentes de terceiros, versões e licenças

As versões reproduzíveis são definidas por `frontend/pnpm-lock.yaml`,
`backend/pom.xml`, imagens Docker e workflows. A tabela registra as dependências
diretas e plataformas centrais; dependências transitivas continuam descritas
nos arquivos de resolução das respectivas ferramentas.

## Frontend

| Componente | Versão declarada | Licença declarada pelo pacote |
| --- | ---: | --- |
| React | 19.3.1 | MIT |
| React DOM | 19.3.1 | MIT |
| Vite | 8.4.0 | MIT |
| TypeScript | 7.0.2 | Apache-2.0 |
| Tailwind CSS | 4.3.5 | MIT |
| @tailwindcss/vite | 4.3.5 | MIT |
| @vitejs/plugin-react | 6.3.0 | MIT |
| Oxlint | 1.95.0, resolvida pelo lockfile | MIT |
| @types/node | 26.6.11, resolvida pelo lockfile | MIT |
| @types/react | 19.3.3, resolvida pelo lockfile | MIT |
| @types/react-dom | 19.3.0, resolvida pelo lockfile | MIT |

## Backend e banco

| Componente | Versão usada | Licença do projeto |
| --- | ---: | --- |
| OpenJDK / Temurin | 21 | GPL-2.0 com Classpath Exception |
| Spring Boot e starters Spring | 4.2.0 | Apache-2.0 |
| Hibernate ORM, via Spring Data JPA | resolvida pelo Maven | LGPL-2.1-or-later |
| Flyway Community | resolvida pelo Maven | Apache-2.0 |
| PostgreSQL JDBC | resolvida pelo Maven | BSD-2-Clause |
| PostgreSQL | 16.16 | PostgreSQL License |

## Ferramentas e hospedagem

| Componente | Uso |
| --- | --- |
| Docker | banco local e imagem do backend |
| GitHub Actions | CI, promoção de branch e artefatos |
| Vercel | hospedagem do frontend |
| Render | hospedagem do backend |
| Neon | PostgreSQL gerenciado |
| ChatGPT e OpenAI Codex | desenvolvimento assistido e geração visual |
| Gemini, Gemini TTS e Google Flow com Veo 3.1 Lite | apoio audiovisual ao vídeo pitch, conforme confirmação do responsável |

Os serviços hospedados são utilizados segundo seus termos de serviço; não são
redistribuídos como componentes do código. A declaração específica de IA está
em [ai-usage.md](ai-usage.md).

Antes da submissão final, qualquer nova dependência deve ser incluída aqui e
verificada quanto às restrições do edital. Este documento não altera nem
substitui os textos de licença dos respectivos projetos.

## Pendência de conformidade com o edital

O Hibernate ORM é uma dependência transitiva usada pelo Spring Data JPA e
declara licença LGPL-2.1-or-later. Embora essa licença permita diversos usos e
tenha condições próprias para bibliotecas, ela pertence à família copyleft. Os
itens 9.5 e 13.5 do edital vedam componentes sob licença de reciprocidade
obrigatória e limitam o uso a licenças permissivas.

Por isso, a compatibilidade do Hibernate com a regra específica do Hacklab deve
ser esclarecida com a organização ou resolvida tecnicamente antes da submissão.
Este documento não afirma conformidade enquanto essa pendência existir.

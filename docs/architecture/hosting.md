# Tecnologias, hospedagem e operação

Inventário conferido nos arquivos do projeto em 4 de dezembro de 2026. As versões abaixo são as declaradas nos manifestos; os lockfiles fixam as resoluções utilizadas na instalação.

## Ferramentas utilizadas

| Área | Ferramentas | Finalidade |
| --- | --- | --- |
| Interface | React ^19.3.1, TypeScript ~7.0.2 | Componentes, estado e tipagem |
| Build e estilo | Vite ^8.4.0, Tailwind CSS ^4.3.5, CSS próprio | Build, desenvolvimento e identidade visual |
| Qualidade frontend | Oxlint ^1.94.0, Playwright ^1.65.2 | Análise estática e jornadas no Chromium |
| API | Java 21, Spring Boot 4.2.0, Spring MVC | HTTP e regras da aplicação |
| Segurança | Spring Security | Sessão, autenticação, autorização e CSRF |
| Persistência | JdbcTemplate, driver PostgreSQL, Flyway | SQL explícito e migrações |
| Dependência adicional | Spring Data JPA / Hibernate | Presente no pom; não caracteriza as relações como mapeamentos ORM |
| Banco local e CI | PostgreSQL 16 | Dados e validação das migrações |
| Build backend | Maven Wrapper | Compilação, testes e empacotamento |
| Entrega | GitHub Actions, Docker, pnpm 11.25.0, Node.js 24 no CI | Verificação e publicação |
| D9 opcional | Solidity, Hardhat ^3.24.0, viem ^2.58.8, OpenZeppelin ^5.6.1 | Contrato, gateway e testes EVM |
| Assistência de IA | ChatGPT, OpenAI Codex; Gemini, Gemini TTS e Flow/Veo no audiovisual | Desenvolvimento e materiais de apresentação; ver declaração própria |

Fontes: [backend/pom.xml](../../backend/pom.xml), [frontend/package.json](../../frontend/package.json), [d9/package.json](../../d9/package.json), [CI](../../.github/workflows/ci.yml). Consulte também [licenças](../references/third-party-licenses.md) e [uso de IA](../references/ai-usage.md). IA não integra o funcionamento da aplicação.

## Hospedagem

```mermaid
flowchart LR
    Usuario[Navegador] -->|HTTPS| Vercel[Frontend na Vercel]
    Vercel -->|Proxy /api| Render[API Java no Render]
    Render -->|JDBC com TLS configurado| Neon[(PostgreSQL no Neon)]
    Render -. opcional .-> Gateway[Gateway D9]
    Gateway -. RPC .-> EVM[Rede EVM de teste]
```

| Componente | Local | Evidência e limite |
| --- | --- | --- |
| Frontend | https://legatum-ten.vercel.app/ | URL pública registrada no README |
| Backend | https://legatum-api.onrender.com | Destino do proxy em frontend/vercel.json |
| Banco | Neon | Provedor adotado no projeto; conexão definida por variáveis privadas |
| D9 | Ambiente opcional | Sem implantação pública verificada; ver documentação D9 |

Esta revisão confirma a arquitetura registrada e os arquivos de configuração, não atesta disponibilidade ou revisão publicada dos provedores neste momento. A versão do PostgreSQL no Neon deve ser conferida no painel; PostgreSQL 16 é a referência local e do CI.

O Render executa o Dockerfile de `backend/`, com health check `/actuator/health`. O blueprint usa plano gratuito e pool reduzido. A Vercel encaminha `/api/:path*` ao Render. O navegador não acessa diretamente o banco. A suspensão do serviço gratuito pode aumentar o tempo do primeiro acesso.

## Configuração sem segredos

| Variável | Uso |
| --- | --- |
| DB_URL | URL JDBC PostgreSQL; em hospedagem, configurar TLS |
| DB_USER / DB_PASSWORD | Credenciais privadas do banco |
| DB_MAX_POOL_SIZE / DB_MIN_IDLE | Limites do pool; blueprint define 3 e 0 |
| APP_ALLOWED_ORIGINS | Origens autorizadas pelo backend |
| SESSION_COOKIE_SECURE / SESSION_COOKIE_SAME_SITE | Atributos do cookie; blueprint define true e none |
| PORT | Porta HTTP, padrão local 8080 |
| D9_GATEWAY_URL / D9_GATEWAY_TOKEN | Integração opcional e autenticação do gateway |
| LEGATUM_SITE_URL | Variável do GitHub para conferir a revisão pública |

A sessão HTTP tem timeout de 30 minutos em `application.yml`; a validade da visita demonstrativa é um mecanismo separado. Não publicar valores privados nem copiar arquivos `.env` para a documentação.

## CI/CD e validação

Pushes e PRs para `desenvolvimento` e `main` executam três jobs: contrato D9, frontend e backend. O backend usa PostgreSQL temporário, executa Maven verify e depois os testes E2E do frontend. Assim, uma falha no job Backend também pode decorrer da navegação Playwright.

Após CI bem-sucedido de um push na main, a promoção atualiza deploy com o mesmo commit. A publicação depende das integrações Git dos provedores. O workflow de verificação compara `/release.json` e `/api/release` com o SHA promovido; gerar um artefato sozinho não comprova publicação.

Consulte [CI/CD](ci-cd.md), [backend](../../backend/README.md), [frontend](../../frontend/README.md) e [D9](../../d9/README.md) para os comandos de execução e as dependências de cada ambiente. O banco é criado/evoluído por Flyway; não se deve editar migrações já aplicadas para atualizar instalações existentes.

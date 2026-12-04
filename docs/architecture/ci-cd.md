# Estratégia de branches e CI/CD

## Branches

- `desenvolvimento`: integração contínua das tasks.
- `main`: entregas validadas e aprovadas.
- `deploy`: espelho do commit de `main` aprovado pelo workflow de CI.

## Fluxo

1. Pushes e pull requests para `desenvolvimento` e `main` executam o workflow `CI`.
2. O CI valida frontend, backend e inicialização do schema pelo Flyway em PostgreSQL.
3. Quando o CI da `main` termina com sucesso, `promotion.yml` promove exatamente o SHA validado para `deploy` por fast-forward.
4. Após atualizar `deploy`, a promoção chama o workflow de publicação com o mesmo SHA. Ele gera os artefatos, consulta `/release.json` na Vercel e `/api/release` pela API do Render. A verificação passa quando os dois identificadores correspondem ao commit promovido e a API consegue consultar o PostgreSQL.

O workflow falha se `deploy` tiver divergido de `main`; não é aplicado force push. Alterações diretas em `deploy` devem ser impedidas pelas regras de proteção do repositório.

## Permissões

- `ci.yml`: somente leitura do conteúdo.
- `promotion.yml`: escrita de conteúdo apenas para atualizar `deploy`.
- `deploy.yml`: somente leitura do conteúdo.

A publicação pelos provedores depende das integrações Git configuradas nos respectivos projetos. A Vercel informa a revisão em `VERCEL_GIT_COMMIT_SHA` e o Render em `RENDER_GIT_COMMIT`. O endereço usado pelo verificador pode ser definido na variável de repositório `LEGATUM_SITE_URL`.

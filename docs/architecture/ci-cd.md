# Estratégia de branches e CI/CD

## Branches

- `desenvolvimento`: integração contínua das tasks.
- `main`: entregas validadas e aprovadas.
- `deploy`: espelho do commit de `main` aprovado pelo workflow de CI.

## Fluxo

1. Pushes e pull requests para `desenvolvimento` e `main` executam o workflow `CI`.
2. O CI valida frontend, backend e inicialização do schema pelo Flyway em PostgreSQL.
3. Quando o CI da `main` termina com sucesso, `promotion.yml` promove exatamente o SHA validado para `deploy` por fast-forward.
4. Um push em `deploy` confirma que seu SHA corresponde ao de `main`, gera os artefatos de frontend e backend e os publica no GitHub Actions.

O workflow falha se `deploy` tiver divergido de `main`; não é aplicado force push. Alterações diretas em `deploy` devem ser impedidas pelas regras de proteção do repositório.

## Permissões

- `ci.yml`: somente leitura do conteúdo.
- `promotion.yml`: escrita de conteúdo apenas para atualizar `deploy`.
- `deploy.yml`: somente leitura do conteúdo.

O destino de hospedagem será definido na EP15. Até lá, `deploy.yml` produz artefatos reproduzíveis sem assumir um provedor externo.

# Frontend do Legatum

Frontend construído com React, TypeScript, Vite e Tailwind CSS.

## Comandos

```bash
pnpm install
pnpm dev
pnpm lint
pnpm build
```

## Deploy na Vercel

Configure `frontend` como diretório raiz do projeto. A Vercel detecta o Vite e
publica o conteúdo gerado em `dist`.

O arquivo `vercel.json` encaminha as chamadas feitas para `/api` ao backend do
Render. Assim, a sessão demonstrativa e a proteção CSRF permanecem no mesmo
domínio visto pelo navegador, sem expor uma URL diferente no código do frontend.

A branch de produção é `deploy`, atualizada pelo fluxo de CI/CD a partir da
`main`.

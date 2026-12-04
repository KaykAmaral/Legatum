# Frontend do Legatum

Frontend construído com React, TypeScript, Vite e Tailwind CSS.

## Comandos

```bash
pnpm install
pnpm dev
pnpm lint
pnpm build
pnpm test:e2e
```

A interface implementa famílias fictícias, cadastro de família em três etapas e cinco perfis. O investidor acrescenta ativos e edita a distribuição em janelas separadas. Após salvamento confirmado, a janela fecha e a confirmação aparece na página. O editor patrimonial não oferece saque. O beneficiário solicita o resgate da própria parcela quando a jornada permite.

## Deploy na Vercel

Configure `frontend` como diretório raiz do projeto. A Vercel detecta o Vite e
publica o conteúdo gerado em `dist`.

O arquivo `vercel.json` encaminha as chamadas feitas para `/api` ao backend do
Render. Assim, a sessão demonstrativa e a proteção CSRF permanecem no mesmo
domínio visto pelo navegador, sem expor uma URL diferente no código do frontend.

A branch de produção é `deploy`, atualizada pelo fluxo de CI/CD a partir da
`main`.

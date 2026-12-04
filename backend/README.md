# Backend do Legatum

Base do backend construída com Java 21, Spring Boot, Spring Data JPA, Flyway e PostgreSQL.

## Desenvolvimento local

Na raiz do repositório, copie `.env.example` para `.env` e substitua a senha de exemplo. Em seguida, inicie o PostgreSQL:

```bash
docker compose up -d database
```

Exporte `DB_URL`, `DB_USER` e `DB_PASSWORD` no ambiente antes de iniciar o backend:

```bash
./mvnw spring-boot:run
```

## Validação

```bash
./mvnw verify
```

As migrations Flyway implementam as entidades do MER aprovado e as tabelas adicionais da demonstração interativa. O Hibernate
está configurado apenas para validar o schema criado pelo Flyway.

## Demonstração interativa

Os endpoints sob `/api/demo/families/{familyId}` mantêm um estado isolado por
sessão para Almeida, Moreau e Schneider. Eles permitem que os avaliadores
alterem ativos e percentuais, criem registros documentais fictícios, revisem,
confirmem, decidam e avancem uma operação. Cada mutação exige autenticação e o
papel correspondente. O envio documental não recebe arquivos ou dados reais.

Cada processo demonstrativo é identificado pela sessão, carteira e beneficiário. A revisão documental em lote, as confirmações e as operações usam transações. O operador consulta sua fila em `GET /api/demo/operations`. A elegibilidade é conferida na solicitação, autorização e execução. A auditoria encadeada registra as novas ações na mesma transação.

A criação de visitas tem limite configurável em `legatum.demo.max-new-sessions-per-hour` (120 por padrão). A reabertura de uma visita válida reutiliza o cadastro existente. Execute a suíte de integração em um banco PostgreSQL descartável, pois há testes que criam e removem seus próprios registros fora da transação de teste.

As rotas de sucessão e a demonstração usam a mesma lista de documentos por jurisdição e a mesma regra de elegibilidade e desconto. Cada novo processo sucessório preserva a quantidade documental exigida na abertura. Processos da API anteriores à migração V18 conservam os três tipos originais. O parecer fiscal da regra C é registrado pelo analista atribuído em `POST /api/succession-cases/{caseId}/fiscal-opinion`. A carteira interativa é alterada pelas rotas da família para impedir que dois fluxos executem operações sobre a mesma parcela.

A manutenção remove em lotes as novas visitas descartáveis após a expiração. As sessões anteriores à introdução desse mecanismo ficam preservadas.

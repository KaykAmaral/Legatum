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

As migrations das entidades serão adicionadas após a consolidação do MER aprovado. O Hibernate está configurado apenas para validar o schema criado pelo Flyway.

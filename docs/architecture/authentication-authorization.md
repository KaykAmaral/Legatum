# Autenticação e autorização

## Modelo adotado

O Legatum usa Spring Security com sessão mantida no backend. O navegador recebe apenas o cookie de sessão `HttpOnly`; senhas não são armazenadas na sessão nem retornadas pelas APIs.

Cada identidade autenticada contém:

- identificador do usuário;
- identificador da sessão demonstrativa;
- exatamente um dos cinco papéis aprovados;
- estado ativo do usuário.

As decisões de autorização combinam papel, sessão e vínculo com o recurso. O padrão é negar o acesso quando uma regra não for atendida.

## Perfis

| Papel técnico | Perfil da demonstração |
| --- | --- |
| `INVESTOR` | Titular |
| `BENEFICIARY` | Beneficiário |
| `CONFIRMER` | Confirmador |
| `ANALYST` | Analista |
| `OPERATOR` | Executor |

## Acesso da banca

As contas e a senha comuns da demonstração são intencionalmente públicas e aparecem na tela de login. Elas não são segredos nem devem ser reutilizadas em outro ambiente. O banco mantém apenas o hash BCrypt da senha.

Senha comum: `legatum-demo`

- `titular@legatum.demo`
- `beneficiario@legatum.demo`
- `confirmador@legatum.demo`
- `confirmador2@legatum.demo`
- `analista@legatum.demo`
- `executor@legatum.demo`

## Controles

- proteção CSRF em operações que alteram estado;
- troca do identificador da sessão após autenticação;
- cookie `HttpOnly` e `SameSite=Strict`;
- validação de usuário ativo e sessão demonstrativa não expirada;
- validação de autorização no backend;
- bloqueio entre sessões;
- bloqueio de confirmação ou execução pelo próprio solicitante;
- respostas sem detalhes internos para autenticação ou autorização negada.

Em produção, `SESSION_COOKIE_SECURE=true` deve ser configurado para que o cookie seja enviado somente por HTTPS.

## Limite desta etapa

A EP03 fornece uma sessão-base com cinco perfis para a avaliação. A criação de uma cópia isolada do cenário para cada visitante pertence à EP13; as políticas implementadas nesta etapa já impedem que uma identidade acesse recursos de outra sessão.

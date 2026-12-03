# Manual da demonstração

## Acesso

Abra [https://legatum-ten.vercel.app/](https://legatum-ten.vercel.app/). A
demonstração não exige cadastro nem configuração. O backend gratuito pode
adormecer; nesse caso, aguarde o primeiro carregamento e tente novamente.

## Roteiro recomendado

1. Clique em **Acessar**.
2. Escolha **Família Almeida** para a regra fictícia A, **Família Moreau**
   para a regra fictícia B ou **Família Schneider** para a regra fictícia C.
3. Acesse cada perfil diretamente. A aplicação preenche as credenciais
   demonstrativas automaticamente.
4. Use **Trocar perfil** para observar a mesma família por outro papel.
5. Use **Sair** para encerrar a autenticação e retornar à página inicial.

## O que observar em cada perfil

| Perfil | Conteúdo demonstrado |
| --- | --- |
| Investidor | Patrimônio, ativos, versão do plano, distribuição e histórico recente |
| Beneficiário | Parcela destinada, processo, linha do tempo e próxima etapa |
| Confirmador | Processo atribuído, evidências verificadas e confirmação pendente |
| Analista | Revisão humana da regra B ou validação fiscal adicional da regra C |
| Operador | Operação patrimonial elegível e separação entre autorização e execução |

A Família Almeida usa a regra fictícia A, sem revisão humana obrigatória, e
apresenta três beneficiários. A Família Moreau usa a regra fictícia B, com
revisão humana obrigatória, e apresenta dois beneficiários. A Família Schneider
usa a regra fictícia C, com validação fiscal adicional, e apresenta quatro
beneficiários. Nomes, retratos, valores e operações são fictícios.

## Isolamento e credenciais

Cada navegador cria uma sessão demonstrativa independente com duração de 24
horas. As contas e a senha da demo são públicas de propósito e não devem ser
reutilizadas em nenhum outro ambiente. O banco mantém somente o hash BCrypt da
senha.

## Limites visíveis

Os painéis permitem navegar entre **Visão geral**, **Processos**, **Evidências**
e **Histórico**, trocar de perfil, trocar de família e sair. As ações críticas
mostram condições e detalhes, mas não simulam aprovação ou execução de uma
operação. Não há upload ou processamento de documentos reais.

Todos os nomes, vínculos, valores, países, jurisdições, evidências, pareceres e
operações exibidos são fictícios.

# Limitações do MVP

Este documento registra limites conhecidos do estado entregue. Eles não devem
ser interpretados como funcionalidades implementadas ou compromissos jurídicos.

## Interface

- Há um painel próprio para cada um dos cinco perfis e navegação entre visão
  geral, processos, evidências e histórico.
- O editor patrimonial do investidor acrescenta ativos e não oferece saque direto. O beneficiário solicita resgate da própria parcela após cumprir as condições da jornada.
- A demonstração permite alterar patrimônio e distribuições e avançar documentos,
  confirmações, análises e operações em uma sessão isolada. Esses registros são
  fictícios e não representam transações financeiras reais.
- O envio de documento cria somente um registro textual demonstrativo; arquivos
  reais não são recebidos, processados ou armazenados.

## Domínio e integrações

- A solução é um protótipo demonstrativo, não um cartório digital em produção.
- Não existe integração com cartórios, governos, instituições financeiras,
  custodiante, identidade civil, assinatura digital, pagamentos ou legislação
  real.
- Evidências são textos fictícios. Arquivos e documentos reais não são aceitos.
- As regras A, B e C são parâmetros fictícios aprovados para a demo.
- Nenhum resultado constitui parecer jurídico ou recomendação financeira.

## Operação

- Render, Vercel e Neon utilizam planos gratuitos; disponibilidade, suspensão e
  tempo de inicialização dependem dos provedores.
- O Render pode adormecer quando ocioso, atrasando a primeira resposta.
- A sessão demonstrativa expira após 24 horas e seus dados são isolados por
  visitante.
- Não há garantia de continuidade, suporte ou retenção própria de produção.

## Segurança e auditoria

- As credenciais demonstrativas são públicas de propósito e não representam um
  modelo adequado para usuários reais.
- A trilha SHA-256 detecta quebras na cadeia armazenada, mas não é blockchain,
  consenso distribuído, carimbo de tempo externo ou prova independente.
- O MVP não implementa credenciais verificáveis W3C; o padrão é apenas uma
  referência prioritária para eventual evolução aprovada.

## Fora do MVP

- O assistente de IA descrito na EP16 permanece pós-MVP.
- Pitch, envio na plataforma e demais atos de submissão são entregas externas ao
  código e precisam ser concluídos pelo responsável do projeto.

## Continuidade dos registros

O navegador recupera o catálogo do servidor pelo identificador da visita. O histórico anterior à individualização continua disponível na visão da família. As novas ações registram a conta autenticada e entram na cadeia de auditoria. Uma confirmação antiga sem autoria individual comprovada precisa ser registrada novamente. Cada processo admite uma operação, que pode usar parte da parcela.

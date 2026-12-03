# Limitações do MVP

Este documento registra limites conhecidos do estado entregue. Eles não devem
ser interpretados como funcionalidades implementadas ou compromissos jurídicos.

## Interface

- Há um painel próprio para cada um dos cinco perfis.
- Os itens laterais **Processos**, **Evidências** e **Histórico** recebem foco
  visual, mas não substituem o conteúdo da visão geral.
- Alguns botões internos comunicam ações planejadas, porém ainda não iniciam
  mutações pela interface.
- O frontend não expõe todos os recursos já disponíveis na API.

## Domínio e integrações

- A solução é um protótipo demonstrativo, não um cartório digital em produção.
- Não existe integração com cartórios, governos, instituições financeiras,
  custodiante, identidade civil, assinatura digital, pagamentos ou legislação
  real.
- Evidências são textos fictícios. Arquivos e documentos reais não são aceitos.
- As regras A e B são parâmetros fictícios aprovados para a demo.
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

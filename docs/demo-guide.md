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
5. Em **Processos**, acompanhe a linha do tempo. Para enviar, revisar ou confirmar documentos, abra **Evidências**.
6. Use **Sair** para encerrar a autenticação e retornar à página inicial.

## O que observar em cada perfil

| Perfil | Conteúdo demonstrado |
| --- | --- |
| Investidor | Patrimônio, ativos, versão do plano, distribuição e histórico recente |
| Beneficiário | Parcela destinada, processo, linha do tempo e próxima etapa |
| Confirmador | Processo atribuído, evidências verificadas e confirmação pendente |
| Analista | Revisão humana da regra B ou validação fiscal adicional da regra C |
| Operador | Operação patrimonial elegível e separação entre autorização e execução |

## Fluxo interativo recomendado

1. Em **Investidor → Visão geral**, abra Editar distribuição para ajustar percentuais ou Editar patrimônio para acrescentar um ativo. A janela fecha após salvamento confirmado e a confirmação aparece na página. Uma família criada pelo avaliador já começa com o plano configurado. Em **Beneficiários**, consulte o estado documental de cada pessoa.
2. Em **Analista → Processos**, clique em **Comunicar evento fictício**. O sistema registra o ator e o horário e disponibiliza aviso interno para cada beneficiário. Também é possível comunicar o evento com um beneficiário já vinculado. Nenhum e-mail ou telefonema é enviado.
3. Em **Beneficiário → Visão geral**, abra o aviso. Em **Processos**, registre a ciência e escolha o canal fictício de contato. Depois, em **Evidências**, envie os registros exigidos. Brasil exige cinco, França três e Alemanha dois. Para famílias novas, informe o país e a data de nascimento de cada beneficiário. Em casos entre países, o sistema combina as exigências maiores de ambos.
4. Para demonstrar um impedimento, em **Analista → Processos**, selecione esse beneficiário e registre a decisão justificada. Portabilidade e resgate ficam bloqueados. O analista pode registrar uma nova justificativa para liberar o recebimento direto; o histórico preserva ambas as ações. O menor também permanece bloqueado até a maioridade fictícia aplicável, independentemente da liberação.
5. Em **Analista → Evidências**, selecione a mesma pessoa, marque as decisões e envie a justificativa. O beneficiário pode reenviar um item rejeitado.
6. Em **Confirmador → Evidências**, selecione a pessoa e confirme. Troque para outro confirmador e registre a segunda confirmação. Há três contas distintas disponíveis; duas assinaturas bastam.
7. Em **Beneficiário → Evidências**, o prazo começa após a segunda confirmação. Para testá-lo, abra uma contestação ou use **Simular fim do prazo**. O analista resolve contestações em **Evidências**. Na França, ele também conclui a análise. Na Alemanha, registra primeiro o parecer fiscal.
8. Com as condições satisfeitas, o beneficiário informa o valor desejado. A portabilidade exige instituição fictícia de destino. O resgate apresenta o desconto da jurisdição e o líquido estimado. Menores ficam bloqueados até a maioridade fictícia configurada: 18 anos no Brasil e 21 na França e Alemanha.
9. Em **Operador → Processos**, autorize a solicitação e confirme sua execução. Confira o débito na visão geral, a última etapa concluída e o autor e a hora no histórico. Repita com outro beneficiário para acompanhar processos independentes.

A linha do tempo é navegável e atualizada pelo estado persistido no backend da
sessão. Etapas futuras permanecem bloqueadas até a conclusão das anteriores.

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

As abas dependem do perfil. O investidor acessa Beneficiários e edita os dados na Visão geral. O operador acompanha solicitações em Processos. Os perfis envolvidos na verificação documental usam Evidências. Também é possível trocar de perfil, trocar de família e sair.

Patrimônio,
distribuições, documentos demonstrativos, confirmações, decisões e operações
são persistidos apenas na sessão isolada da demonstração. Não há upload ou
processamento de documentos reais.

Todos os nomes, vínculos, valores, países, jurisdições, evidências, pareceres e
operações exibidos são fictícios.

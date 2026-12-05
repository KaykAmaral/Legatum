# Declaração de uso de inteligência artificial — Legatum

## Objetivo

Esta declaração informa a assistência de IA na construção do Legatum e na preparação do vídeo pitch, para os itens 9.2 e 9.4 do Edital nº 01/2026 do Hacklab Glina. O texto integral desses itens não foi localizado no repositório; o responsável deve conferir a correspondência formal antes da submissão. O levantamento usa o histórico disponível, os commits, os arquivos do projeto e as utilizações audiovisuais confirmadas por Kayk Eduardo Stedano Amaral. Não existe inventário confiável de todos os prompts, versões de modelos ou autoria linha a linha.

## Ferramentas utilizadas

| Ferramenta | Empresa | Modelo conhecido | Finalidade e etapa | Evidência |
| --- | --- | --- | --- | --- |
| ChatGPT | OpenAI | Versões específicas não consolidadas | Interpretação do regulamento; concepção; requisitos; regras de negócio; modelagem e arquitetura; planejamento; identidade visual e imagens do site; storytelling, roteiro, direção criativa, storyboards e prompts do pitch. | Histórico e confirmação do responsável. |
| OpenAI Codex | OpenAI | Versões específicas não inventariadas | Produção e alteração de código, migrações, testes, CI, infraestrutura e documentação; revisão, depuração e segurança. | Histórico, arquivos e commits. |
| Gemini no Google AI Pro | Google | Versão específica não confirmada | Análise de capturas reais da interface, paleta e identidade visual; análise da narração; planejamento da sincronização; prompts individuais das cenas animadas. | Confirmação do responsável. |
| Gemini TTS | Google | Versão específica não confirmada | Síntese do roteiro em narração artificial em português brasileiro para o pitch. | Confirmação do responsável. |
| Google Flow | Google | Veo 3.1 Lite, conforme informado | Animações do pitch, motion graphics em 2.5D e representação conceitual da jornada sucessória. | Confirmação do responsável. |

Ferramentas convencionais como Java, React, PostgreSQL, GitHub Actions, Render e Vercel não são classificadas como IA. Nenhuma outra ferramenta foi incluída sem evidência ou confirmação.

## Contribuições no projeto

O Codex atuou diretamente na implementação, além de sugerir soluções. O histórico registra contribuições em autenticação e autorização por perfil, sessões demonstrativas, famílias e beneficiários, patrimônio e distribuição, comunicação do evento, evidências, confirmações independentes, contestações, jurisdições versionadas, portabilidade e resgate, auditoria e integração demonstrativa D6/D9. Produziu ou alterou serviços e endpoints Java, migrações SQL, telas React, testes, workflows de CI e documentação. Exemplos verificáveis estão em `backend/src/main`, `backend/src/test`, `frontend/src`, `frontend/e2e`, `d9`, `.github/workflows` e `docs`. Os commits não atribuem com precisão cada linha a uma pessoa ou ferramenta.

Kayk Eduardo Stedano Amaral definiu o problema, forneceu o enunciado, aprovou decisões, orientou prioridades e alterações visuais, testou fluxos, relatou falhas e controla commits e entrega. O histórico confirma revisões e testes humanos pontuais; não permite afirmar que cada linha, mídia ou teste foi revisado pessoalmente. Testes automatizados e CI validam somente os cenários executados. A responsabilidade pela seleção, revisão final e submissão dos materiais é humana.

## Limites e uso na aplicação

As ferramentas podem gerar código, texto e mídia incorretos ou semelhantes a conteúdo de terceiros. As regras sucessórias e jurisdições demonstradas são fictícias; as saídas não substituem parecer jurídico nem decisão financeira real. O Legatum não chama ChatGPT, Codex, Gemini, Gemini TTS, Flow ou Veo durante sua execução. Essas ferramentas auxiliaram a construção e a produção audiovisual. O assistente de IA da EP16 está planejado e fora do MVP. A trilha SHA-256 comprova integridade de registros: não é IA nem, por si só, blockchain. O módulo D9 é distinto dessa auditoria.

## Licenciamento e propriedade intelectual

Os [termos da OpenAI](https://openai.com/policies/terms-of-use/) tratam da titularidade da saída entre usuário e provedora, sujeitos à lei aplicável; os [termos de serviço](https://openai.com/policies/service-terms/) alertam que código gerado pode estar sujeito a licenças de terceiros. Os [termos gerais do Google](https://policies.google.com/terms) dizem que a empresa não reivindica propriedade do conteúdo original gerado em seus serviços; a [FAQ do labs.google/fx](https://labs.google/fx/faq) remete aos termos aplicáveis. Isso não comprova compatibilidade automática com o edital. É necessário conferir os termos específicos vigentes, os insumos do vídeo e as licenças de terceiros. O inventário de dependências está em [componentes, versões e licenças](third-party-licenses.md).

## Pendências de confirmação humana

- Conferir o texto integral dos itens 9.2 e 9.4 do edital com esta declaração.
- Confirmar versões exatas dos modelos do ChatGPT, Codex, Gemini e Gemini TTS, se exigidas.
- Conferir termos específicos das ferramentas do Google e direitos sobre música, imagens, fontes e outros insumos efetivos do vídeo.
- Confirmar que o vídeo final incorpora a narração e as animações descritas; o arquivo final não foi localizado no repositório.
- Resolver ou esclarecer as pendências de licenciamento de dependências já apontadas na documentação técnica.

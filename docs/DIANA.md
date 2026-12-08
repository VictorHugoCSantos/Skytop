# Módulo Diana (Mythological Ritual) — Skytop 1.2-beta

**Beta não testada em jogo.** Lógica de rastreio coberta por 15 testes JUnit; a camada que toca o Minecraft só foi checada contra stubs.

## Como foi pesquisado
Leitura de código de **SkyHanni** (LGPL-2.1, branch `beta`: `features/event/diana`, `events/diana`, `config/features/event/diana`, mixins de partículas, repo de dados) e **SkyblockOverhaul/SBO** (Apache-2.0, branch `dev`: `diana/*`, `diana/burrows`, `diana/tracker`, `diana/guesses`, `diana/sphinx`, asset `hub_spots.bin.gz`). Nada foi copiado: a lógica foi entendida e reescrita do zero para o Skytop. Os formatos de mensagem do chat vêm das linhas de exemplo nos testes desses projetos (fatos de formato, não código). A lista de perguntas da Sphinx vem do repositório de dados do SkyHanni (MIT). O asset binário do SBO (`hub_spots.bin.gz`) **não** foi usado.

## O que está implementado (módulo `diana`, desligado por padrão)
| Recurso | Como funciona | Controle |
|---|---|---|
| Rastreio por chat | burrows cavados, passo/total da corrente (expira em 30 min), correntes concluídas, criaturas (12 tipos), contador "desde a última" por criatura, moedas, drops de tesouro e de criaturas | sempre com o módulo ligado |
| Ritual ativo? | perk "Mythological Ritual"/"Perkpocalypse" nos dados públicos de eleição; mensagem "ritual isn't active"; ou um burrow cavado recentemente | `assumeRitualActive` |
| Espada na hotbar | procura Ancestral/Archaic/Deific Spade pelo nome nos 9 slots da hotbar (a cada 1 s) | `requireSpade` |
| Alertas | criatura rara (Sphinx, Minos Inquisitor, King Minos, Manticore), drop raro, fim de corrente | `alertRareMob`, `alertRareDrop`, `alertChain` |
| Lucro | moedas + valor de venda instantânea no Bazaar dos drops com preço; itens sem preço aparecem como "sem preço". Precisa do módulo Bazaar ligado para preços | — |
| Ajuda da Sphinx | avisa a resposta da pergunta (nunca responde por você) | `sphinxHelper` |
| 4 painéis de HUD independentes | status/corrente, criaturas, lucro, burrows próximos | `showStatus`, `showTracker`, `showProfit`, `showBurrows`, `hideWhenIdle` |
| Comandos | `/skytop diana`, `/skytop diana total`, `/skytop diana reset session\|all` | — |
| Persistência | totais salvos na config; a sessão não | — |

## O que NÃO está implementado (e por quê)
| Recurso | Motivo |
|---|---|
| **Detecção de burrows por partículas** | A lógica está pronta e testada (`BurrowParticles`, `BurrowMap`, evento `Events.ParticleEvent`), **mas nada no jogo publica esse evento**. O Fabric API não expõe partículas; o SkyHanni usa um *mixin* no `ClientPacketListener`. O Skytop não tem mixins e o nome do método-alvo no 26.2 **não pôde ser confirmado** aqui (o próprio SkyHanni tem um comentário de troca `tryAddParticle`→`handleParticleEvent` para 26.2). Um mixin errado pode impedir o jogo de abrir, então não o escrevi às cegas. Enquanto não houver fonte, o painel "burrows próximos" fica vazio. As assinaturas de partícula (tipo, quantidade, velocidade, espalhamento) são do SkyHanni e **não foram validadas no jogo** com o Skytop. |
| Palpite de burrow por seta/espada (guess) | Depende das partículas acima. |
| Waypoints/destaque de criaturas raras, partilha no chat do grupo | Exige leitura de entidades do mundo e envio automático de chat (não feito de propósito). |
| Aviso de pet Griffin | O mod não lê o pet atual. |
| Resposta automática da Sphinx | Evitado de propósito (automação). |
| Estatísticas por eleição, lootshare, rates, conquistas, guia | Fora desta entrega. |
| Esconder mensagens de chat da Diana | O Skytop não altera o chat recebido. |

## Para ligar as partículas depois
1. Confirmar no 26.2 o método do `ClientPacketListener` que processa `ClientboundLevelParticlesPacket` (use `javap` no jar do jogo).
2. Criar um mixin com `@Inject(..., require = 0)` e `skytop.mixins.json`, e publicar `Events.ParticleEvent(tipo sem namespace, x, y, z, dx, dy, dz, velocidade, quantidade)` com `getParticle()`, `getX/Y/Z`, `getXDist/YDist/ZDist`, `getMaxSpeed`, `getCount` (todos existem no índice do 26.2).
3. Nenhuma outra mudança é necessária: o módulo já escuta o evento.

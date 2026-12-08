# Status de implementação — Skytop 1.2-beta

Legenda: ✅ implementado e testado aqui (testes JUnit/scan) · 🟡 implementado, **precisa de teste em jogo** · ⬜ não implementado.

## Verificação feita neste ambiente
- ✅ `core/`: compila com `-Xlint:all` sem avisos; 136 testes passam (inclui 23 da camada `Actions` e 15 do Profile Viewer) (config/migração, cache, banco de itens, busca, árvore, modelo do navegador, Mayor, Fire Sale, gravador de amostras, módulos, integridade, segurança).
- ✅ `tools/SecurityScan.java`: passa no código real; detecta arquivos de teste ruins.
- 🟡 `platform/`: compilado apenas contra **stubs escritos à mão** (assinaturas conferidas num índice das classes reais de 26.2 extraído dos jars do usuário; 121 membros confirmados no índice, 11 assumidos, mais as chamadas de renderização do Profile Viewer: existência confirmada no índice, mas **se são `static` e a ordem dos parâmetros float não foi verificada** — lista abaixo). Isso prova consistência interna, **não** compatibilidade real.
- ⬜ Não foi possível: baixar Minecraft 26.2/Fabric/Loom (proxy), usar JDK 25 (só havia 21), gerar o `.jar`, rodar o jogo. **Nenhum jar foi produzido.**

## Funcionalidades
| Item | Estado |
|---|---|
| Sistema de módulos, isolamento de falhas | ✅ (core) |
| Config atômica, backups, corrompido, reset | ✅ |
| Comandos `/skytop ...` | 🟡 |
| Interface central `/skytop`/`/st`: cartões, módulos e ajustes, páginas HUD/Bazaar/Slayer/Diana/Waypoints/Atalhos/Visualizador/Dados/Config/Diagnóstico, diálogo de confirmação | ✅ lógica (`Actions`) · 🟡 telas (nunca vistas em jogo) |
| Editor de HUD + layouts | ✅ modelo · 🟡 tela |
| Render de HUD in-game | 🟡 |
| Atalhos de comando + tela | ✅ lógica · 🟡 tela/tecla |
| `/pv`, `/skytop pv`, `/st pv` (Profile Viewer em jogo) | 🟡 núcleo testado (15 testes, sem rede); tela e renderização nunca vistas em jogo; sem chamada real à Mojang/Hypixel |
| Bazaar (API pública) | ✅ parsing/cálculo · 🟡 rede/HUD |
| Slayer | ✅ lógica · 🟡 detecção por mensagens do chat do Hypixel |
| Waypoints | ✅ lógica · 🟡 HUD/distância |
| Alertas/notificações, Info | 🟡 |
| Rastreador de flips (registro manual, imposto configurável, persistência) | ✅ lógica · 🟡 comandos/HUD |
| Aviso de inventário cheio (só lê quantos slots estão ocupados) | ✅ lógica · 🟡 leitura do inventário em jogo |
| HUD do Bazaar com cache (sem recalcular texto a cada frame) | ✅ |
| Atualização segura (SHA-256, Ed25519) | ✅ primitivas · 🟡 fluxo; não baixa nem executa nada |
| Assinatura de releases | ⬜ sem infraestrutura de chaves (por isso só checksum) |
| P2P | ⬜ só interfaces (1.1+) |
| **1.2** Instalação limpa: módulos opcionais desligados, boas-vindas única | ✅ lógica · 🟡 mensagem/tela em jogo |
| **1.2** Config versionada (esquema 2) com migração, backup/restauração/reset | ✅ |
| **1.2** Cache persistente (SHA-256, expiração, recuperação, último dado bom, `/skytop cache`) | ✅ |
| **1.2** Lista de itens: parser em streaming, validação, duplicados, busca, árvore, modelo do navegador | ✅ (testado com amostras no formato real, **não** com a resposta completa de 4 MB) · 🟡 rede |
| **1.2** Validação em `/skytop bazaar add` | ✅ lógica · 🟡 comando |
| **1.2** Telas: Dashboard (seções recolhíveis) e navegador de itens (árvore, grade paginada, detalhes) | 🟡 desenhadas sem ver o jogo; espere ajustes visuais |
| **1.2** Mayor e Fire Sale (cache, fallback, alertas únicos persistentes) | ✅ lógica/parsers · 🟡 rede/notificações em jogo |
| **1.2** Detecção automática de ordens do Bazaar | ⬜ **inativa**: sem formatos verificados (docs/BAZAAR_DETECTION.md); gravador local de amostras ✅ lógica · 🟡 chat |
| **1.2** Ícones dos itens | 🟡 tabela parcial de nomes antigos; cabeças com skin não são renderizadas |
| **1.2** HUD próprio para Mayor/Fire Sale | ⬜ (só comandos e Dashboard) |
| **1.2** Agrupamento por atividade (mining/farming/...) | ⬜ a API não fornece; usa `category` e famílias de ids |
| **1.2** Diana: rastreio por chat, corrente, criaturas, drops, lucro, alertas, HUD, comandos | ✅ lógica (15 testes) · 🟡 chat/hotbar/HUD em jogo |
| **1.2** Diana: partículas de burrow | ⬜ classificador e mapa prontos e testados, **sem fonte** (precisa de mixin; docs/DIANA.md) |
| **1.2** Diana: palpite por seta/espada, waypoints de criaturas, aviso de pet | ⬜ |
| Ícone, mixins, tradução além de en/pt-BR | ⬜ |

## Suposições de API não verificadas (11)
`Command.run`, construtores de `KeyMapping`/`EditBox`/`Screen`, `LocalPlayer.getPlainTextName`,
`ClickEvent.OpenUrl/SuggestCommand/CopyToClipboard`, `HoverEvent.ShowText`. Se o compilador reclamar, é aqui.
Novos na 1.1 (confirmados no índice de classes reais): `Inventory.getNonEquipmentItems`, `NonNullList.get/size`, `ItemStack.isEmpty`. Não confirmado: se essa lista inclui só os 36 slots principais.
Também assumidos: id do plugin Loom, nome exato dos artefatos Fabric API 0.161.1+26.2, e que `Minecraft.gui.screen()` é a forma de obter a tela atual.

## Suposições de API novas na 1.2 (conferidas no índice das classes reais do 26.2)
`GuiGraphicsExtractor.item/enableScissor/disableScissor/fill`, `EditBox.setResponder/setHint/setValue/getValue`, `AbstractWidget.active/visible`,
`BuiltInRegistries.ITEM`, `Registry.getOptional(Identifier)`, `Identifier.tryParse`, `new ItemStack(ItemLike)`. Não conferido: o tipo exato dentro
do `Optional` de `getOptional` (o código compila com `Item` ou `Holder.Reference`, mas isso só se confirma no build real).
Tooltips são desenhados pelo próprio Skytop (não usam `setTooltipForNextFrame`, cuja lista genérica não foi verificada).

## Riscos conhecidos
- Mensagens do Hypixel usadas por Slayer/alertas podem mudar; os módulos falham de forma isolada.
- Layout de telas desenhado sem ver o jogo: espere ajustes visuais.
- Hypixel: o mod não automatiza nada, mas conformidade com regras do servidor não é garantida.
- 1.2: a primeira abertura do navegador baixa ~4 MB; se a rede falhar, nada aparece até o botão "Refresh data" funcionar.
- 1.2: o mod nunca usa chave de API; se você publicou uma, revogue-a.

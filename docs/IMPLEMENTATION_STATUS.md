# Status de implementação — Skytop 1.1-beta

Legenda: ✅ implementado e testado aqui (testes JUnit/scan) · 🟡 implementado, **precisa de teste em jogo** · ⬜ não implementado.

## Verificação feita neste ambiente
- ✅ `core/`: compila com `-Xlint:all` sem avisos; 50 testes passam (config, backup/restore, settings, atalhos, HUD, módulos, integridade, segurança).
- ✅ `tools/SecurityScan.java`: passa no código real; detecta arquivos de teste ruins.
- 🟡 `platform/`: compilado apenas contra **stubs escritos à mão** (assinaturas conferidas num índice das classes reais de 26.2 extraído dos jars do usuário; 121 membros confirmados no índice, 11 assumidos — lista abaixo). Isso prova consistência interna, **não** compatibilidade real.
- ⬜ Não foi possível: baixar Minecraft 26.2/Fabric/Loom (proxy), usar JDK 25 (só havia 21), gerar o `.jar`, rodar o jogo. **Nenhum jar foi produzido.**

## Funcionalidades
| Item | Estado |
|---|---|
| Sistema de módulos, isolamento de falhas | ✅ (core) |
| Config atômica, backups, corrompido, reset | ✅ |
| Comandos `/skytop ...` | 🟡 |
| Menu `/skytop gui` (lista, rolagem, ajustes) | 🟡 |
| Editor de HUD + layouts | ✅ modelo · 🟡 tela |
| Render de HUD in-game | 🟡 |
| Atalhos de comando + tela | ✅ lógica · 🟡 tela/tecla |
| `/pv` e `/skytop pv` | 🟡 |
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
| Ícone, mixins, tradução além de en/pt-BR | ⬜ |

## Suposições de API não verificadas (11)
`Command.run`, construtores de `KeyMapping`/`EditBox`/`Screen`, `LocalPlayer.getPlainTextName`,
`ClickEvent.OpenUrl/SuggestCommand/CopyToClipboard`, `HoverEvent.ShowText`. Se o compilador reclamar, é aqui.
Novos na 1.1 (confirmados no índice de classes reais): `Inventory.getNonEquipmentItems`, `NonNullList.get/size`, `ItemStack.isEmpty`. Não confirmado: se essa lista inclui só os 36 slots principais.
Também assumidos: id do plugin Loom, nome exato dos artefatos Fabric API 0.161.1+26.2, e que `Minecraft.gui.screen()` é a forma de obter a tela atual.

## Riscos conhecidos
- Mensagens do Hypixel usadas por Slayer/alertas podem mudar; os módulos falham de forma isolada.
- Layout de telas desenhado sem ver o jogo: espere ajustes visuais.
- Hypixel: o mod não automatiza nada, mas conformidade com regras do servidor não é garantida.

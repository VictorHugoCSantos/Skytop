# Interface central e comandos

`/skytop` ou `/st`, sem argumentos, abre a interface do Skytop. Também abre pela tecla "Abrir menu do Skytop" (padrão: Shift direito). É a **única** forma de abrir a interface: `/skytop gui`, `/skytop dashboard` e `/skytop items` foram removidos (as telas continuam, abertas pelos cartões). `/skytop hud edit` continua abrindo o editor de HUD, como pedido.

Os demais comandos são atalhos opcionais para o chat. Nada depende deles.

## Como é construído (sem duplicação)

```
chat: /skytop <algo>  ──┐
                        ├──►  core/actions/Actions  ──►  módulos, configurações, HUD, trackers, config...
interface: botão/link ──┘     (um método por operação, devolve ActionResult)
```

* `Actions` (Java puro, no `core`) é a única implementação de cada operação. Comandos e telas só chamam esses métodos e mostram o `ActionResult` (ok, mensagem, linhas de detalhe). Os textos são escritos uma vez.
* Não há estado próprio da interface: as páginas reconstroem as linhas **a cada quadro** a partir do estado vivo do mod (módulos, layouts, trackers). Qualquer mudança, venha de onde vier (botão, atalho, resultado de uma operação em segundo plano), aparece no quadro seguinte.
* Persistência: as ações chamam `core.requestSave()` (salvamento atrasado e atômico); as telas salvam ao fechar.
* Confirmação de ações destrutivas fica na camada de apresentação: caixa de diálogo na interface (`ConfirmScreen`, onde Enter **não** confirma), palavra `confirm` no chat onde já existia.
* Operações demoradas (preços do Bazaar, atualização de dados, verificação de atualização, SHA-256 do jar) rodam no worker do Skytop, recusam iniciar duas vezes (`Actions.isBusy`), desativam o botão e mostram "carregando" até terminar.

## Mapa: funcionalidade, página, comando

| Área | Interface (cartão › o que faz) | Comando equivalente | Método |
|---|---|---|---|
| Módulos | Módulos › ligar/desligar, estado, todas as configurações, listas (adicionar/remover), resetar módulo | `modules`, `module <id> on\|off\|toggle`, `get`, `set`, `list ... add\|remove` | `module`, `describeSettings`, `setSetting`, `editList`, `resetModuleSettings` |
| HUD | HUD › usar/criar/renomear/excluir/redefinir layout, mostrar/ocultar/redefinir elemento, abrir editor (arrastar) | `hud edit\|layouts\|layout\|new\|delete\|reset\|toggle` | `hudSwitch`, `hudCreate`, `hudRename`, `hudDelete`, `hudResetLayout`, `hudResetElement`, `hudToggleElement` |
| Bazaar | Bazaar › atualizar preços, preço de um item, rastrear/remover, comprar/vender com quantidade e preço unitário, histórico e holdings, resetar sessão/tudo | `bazaar [refresh\|price\|add\|remove]`, `bazaar flip [history\|buy\|sell\|reset session\|reset all confirm]` | `bazaarRefresh`, `bazaarPrice`, `bazaarTrack`, `bazaarUntrack`, `flipTrade`, `flipHistory`, `flipResetSession`, `flipResetAll` |
| Slayer | Slayer › estatísticas, progresso, resetar | `slayer [reset]` | `slayerLines`, `slayerReset` |
| Waypoints | Waypoints › lista com distância, adicionar por coordenadas ou posição atual, remover, limpar | `waypoint set\|remove\|list\|clear` | `waypointSet`, `waypointSetHere`, `waypointRemove`, `waypointClear` |
| Atalhos | Atalhos › lista, criar (nome, tecla capturada, comando), remover | `shortcut list\|add\|remove` | `shortcutAdd`, `shortcutRemove` |
| Visualizador | Visualizador › pesquisar nome, abrir no navegador, enviar link ao chat, trocar site | `pv <jogador>` | `profileUrl`, `profileOpen`, `profileSendLink` |
| Config | Config › recarregar, resetar (com backup), listar e restaurar backups | `config reload\|reset [confirm]\|backups\|restore` | `configReload`, `configReset`, `configBackups`, `configRestore` |
| Diagnóstico | Diagnóstico › doctor, segurança, verificar atualização (e ligar/desligar), SHA-256 do jar | `doctor`, `security`, `update`, `verify` | `doctorLines`, `securityLines`, `updateCheck`, `verifyJar` |
| Diana | Diana › estado, estatísticas (sessão ou total), resets | `diana [total\|reset session\|reset all]` | `dianaLines`, `dianaResetSession`, `dianaResetAll` |
| Dados | Dados e cache › mayor, Fire Sales, itens, detecção de ordens, cache em disco, atualizar, limpar, apagar amostras | `mayor`, `firesale`, `orders [samples\|clear]`, `cache [refresh\|clear]` | `mayorLines`, `fireSaleLines`, `ordersLines`, `cacheLines`, `dataRefresh`, `cacheClear`, ... |
| Itens | Navegador de itens | (nenhum) | — |
| Visão geral | Overview › boas-vindas, interruptores por categoria, dados ao vivo | (nenhum) | `module` |

Confirmação na interface: excluir layout, resetar layout, resetar flips (sessão e tudo), resetar Slayer, resetar Diana (sessão e total), limpar waypoints, limpar cache, apagar amostras do Bazaar, restaurar backup, resetar tudo.

## Limites conhecidos (dito com franqueza)

* **Nada disto foi visto em jogo.** O `core` (inclusive `Actions`) tem 23 testes dedicados que passam; as telas e os comandos foram só checados contra stubs de API (veja `IMPLEMENTATION_STATUS.md`). Layout, rolagem, foco de campos de texto e cliques são o que mais precisa de teste.
* "Alterações por comando refletem na interface aberta": o chat é uma tela própria, então não dá para digitar um comando com uma tela do Skytop aberta. O que vale na prática é: a interface sempre lê o estado vivo (mudou por atalho, por tarefa em segundo plano ou ao voltar do chat, aparece), e comandos e botões usam os mesmos métodos.
* O Profile Viewer é uma tela do próprio jogo (`ProfileViewerScreen`) alimentada pela API do Hypixel com a chave do usuário; veja `docs/PROFILE_VIEWER.md` para o que está e o que não está implementado. O botão "Web" ainda abre a página pública no navegador, só para os hosts `sky.shiiyu.moe`, `plancke.io` e `github.com`.
* O histórico de trades do Bazaar guarda os últimos 30 da sessão em memória (não vai para o disco); em disco ficam os totais e o que você mantém em estoque.
* Campos de texto voltam vazios ao redimensionar a janela ou depois de uma caixa de confirmação (a tela é reconstruída).
* A verificação do jar só funciona quando o Skytop roda de um `.jar` (não no ambiente de desenvolvimento).
* O estado "carregando" é um texto com pontos animados, não uma barra de progresso.

## Checklist de teste em jogo
1. `/skytop` e `/st` abrem o hub; `/skytop gui` dá erro de comando desconhecido; `/skytop help` lista os comandos.
2. Cada cartão abre sua página e **Voltar** retorna ao hub; ESC sobe um nível.
3. Módulos: ligar/desligar, alterar um número, uma cor, adicionar e remover item de lista.
4. HUD: criar "teste", renomear para "teste2", usar outro layout, excluir "teste2" (pede confirmação); ocultar/mostrar elemento; abrir o editor e voltar.
5. Bazaar: Atualizar preços (botão desativa durante a operação); rastrear `ENCHANTED_DIAMOND`; comprar 1.5k a 1.2k; vender 500 a 2k; ver histórico/holdings; resetar sessão e tudo (confirmações).
6. Waypoints: "Usar minha posição", adicionar, ver distância, remover, limpar tudo (confirmação).
7. Atalhos: criar e remover; apertar a tecla fora de menus.
8. Visualizador: nome válido abre o navegador; nome inválido mostra erro; "Enviar link ao chat" imprime link clicável.
9. Config: gerar backups alterando algo, restaurar um (confirmação); resetar tudo (confirmação, módulos voltam a desligado).
10. Diagnóstico: verificar atualização sem rede não trava; SHA-256 do jar confere com `SHA256SUMS.txt`.
11. Repetir pelo chat as mesmas operações e conferir que o resultado é igual ao da interface.

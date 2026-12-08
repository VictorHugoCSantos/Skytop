# Skytop 1.2-beta

> Novo na 1.2: todos os módulos opcionais começam **desligados**; `/skytop dashboard`, `/skytop items`, `/skytop mayor`, `/skytop firesale`, `/skytop cache`, `/skytop orders`, `/skytop diana` (veja `docs/DIANA.md`: partículas de burrow ainda sem fonte). Veja `RELEASE_NOTES_1.2-beta.md` e `docs/IMPLEMENTATION_STATUS.md` (feito / incompleto / aguardando dados reais / sem teste).

Utilitário para Hypixel SkyBlock (Fabric, Minecraft 26.2). Autor: Heartbrokxn.

> **Status: beta NÃO TESTADO em jogo.** O código foi escrito sem acesso ao Minecraft 26.2 e
> às dependências Fabric (o ambiente de desenvolvimento bloqueava esses downloads).
> A camada `core` (Java puro) compila e tem 83 testes passando; a camada `platform`
> (que toca o Minecraft) foi apenas checada contra stubs de API. **Nenhum .jar é distribuído**:
> compile localmente (veja `docs/BUILD_AND_TEST.md`).

## O que faz
- Sistema de módulos com liga/desliga individual e isolamento de falhas
- Configuração com backup, restauração e reset; interface de configuração (`/skytop gui`)
- Editor de HUD com layouts nomeados (arrastar, escala, visibilidade)
- Atalhos de comandos personalizados (um comando por tecla, sem encadeamento)
- `/skytop pv` (e `/pv`, opcional) abre links de perfil em SkyCrypt/Plancke — não substitui o comando do servidor sem você ativar
- Bazaar (API pública do Hypixel) com **rastreador de lucro de flips** (manual), Slayer (contador de sessão), Waypoints locais, Alertas, aviso de inventário cheio, Info
- Atualização segura (desligada por padrão): checksum SHA-256 e Ed25519 antes de qualquer uso

## O que NÃO faz (de propósito)
Sem macros, sem automação de jogo, sem leitura de tokens/sessão, sem telemetria. P2P fica para 1.1+.

## Comandos
```
/skytop gui                      abre o menu
/skytop modules | module <id> on|off|toggle
/skytop get|set <módulo> [config] [valor]
/skytop list <módulo> <config> add|remove <valor>
/skytop hud edit|layouts|layout <nome>|new <nome>|delete <nome>|reset [elemento]|toggle <elemento>
/skytop bazaar [refresh|price <item>|add <item>|remove <item>]
/skytop bazaar flip [buy|sell <item> <qtd> <preço unit.>|reset session|reset all confirm]
/skytop slayer [reset]
/skytop waypoint set <nome> [x y z] | remove <nome> | list | clear
/skytop shortcut list | add <nome> <tecla> <comando> | remove <nome>
/skytop pv <jogador>             link para perfil público
/skytop config reload|reset [confirm]|backups|restore <arquivo>
/skytop doctor | security | update
```
`/pv` só é registrado pelo Skytop se `takeOverPv` estiver ligado (padrão: desligado).

## Compilar
Instale JDK 25 e rode `build.bat` (Windows) ou `./build.sh`. Detalhes: `docs/BUILD_AND_TEST.md`.

## Documentação
`SECURITY.md`, `PRIVACY.md`, `docs/ARCHITECTURE.md`, `docs/IMPLEMENTATION_STATUS.md`,
`docs/FEATURE_COMPARISON.md`, `docs/P2P_DESIGN.md`.

Licença: MIT.

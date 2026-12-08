# Compilar, instalar e testar

## Requisitos
- JDK 25 (ex.: Temurin 25). `java -version` deve mostrar 25.
- Acesso à internet para Maven (maven.fabricmc.net, repo Mojang, Maven Central).
- Minecraft 26.2 + Fabric Loader ≥ 0.19.3 + Fabric API 0.161.1+26.2.

## Compilar (Windows)
```
build.bat
```
O jar sai em `build\libs\skytop-1.2-beta.jar`. Linux/macOS: `./build.sh`.
Passos equivalentes: `gradlew.bat build`. O build roda os testes do core e o `SecurityScan`.

## Instalar
1. Instale o Fabric Loader para 26.2 pelo instalador oficial.
2. Copie `fabric-api-0.161.1+26.2.jar` e `skytop-1.2-beta.jar` para `%APPDATA%\.minecraft\mods`.
3. Inicie o perfil Fabric.

## Checklist de teste em jogo
1. O jogo abre sem crash; o log mostra "Skytop 1.2-beta".
2. `/skytop` (e `/st`) abre a interface com os cartões; `/skytop help` mostra a ajuda no chat. Abrir cada cartão (Módulos, HUD, Bazaar, Slayer, Diana, Waypoints, Atalhos, Visualizador, Itens, Dados, Config, Diagnóstico) e conferir o checklist de `docs/GUI_AND_COMMANDS.md`.
3. `/skytop hud edit`: arrastar elementos, escala, salvar/trocar/excluir layout; ESC salva e sai.
4. Tecla de atalho (Controles > Skytop) abre o menu.
5. Atalhos de comando: criar um na tela Atalhos (ou com `/skytop shortcut add <nome> <tecla> <comando>`), apertar a tecla, ver o comando executado uma vez.
6. Bazaar (no Hypixel): HUD mostra preços após alguns segundos; sem internet, não trava.
7. Slayer: iniciar/terminar um slayer e ver contador/estatísticas.
8. Waypoints: criar, listar, remover; ver no HUD/alerta de distância.
9. `/pv nome`, `/skytop pv nome`, `/st pv nome`: sem chave a tela pede a chave; com chave (sua) carregar um jogador real, trocar abas, trocar de perfil na barra de baixo, testar Load Status, janela pequena/grande, nome inexistente, chave errada (403). Checklist completo em `docs/PROFILE_VIEWER.md`.
10. Reset: `/skytop config reset confirm` cria backup e restaura os padrões.
11. Corromper o JSON de config: o mod move o arquivo e inicia com padrões.

## Problemas prováveis (assumidos, não verificados)
- **Plugin Loom:** o id usado é `net.fabricmc.fabric-loom` (versão 1.19.4). Se o Gradle não achar,
  tente `fabric-loom` em `build.gradle` e `settings.gradle`.
- **Versões:** se `fabric-api` 0.161.1+26.2 ou o Loader não existir no Maven, ajuste `gradle.properties`
  (veja https://fabricmc.net/develop).
- **API de GUI 26.2** (`GuiGraphicsExtractor`, `extractRenderState`): checada só contra stubs. Erros de
  compilação nas classes `platform/*` indicam diferença de assinatura; corrija a chamada indicada.
- **Fundo de telas:** se o fundo escurecer duas vezes, remova a chamada de `extractBackground` em `MenuScreen`.
- **Mixins:** não há. Não deve haver conflito com outros mods.

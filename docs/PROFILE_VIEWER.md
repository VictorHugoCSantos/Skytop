# Profile Viewer dentro do jogo

`/pv <jogador>`, `/skytop pv <jogador>` e `/st pv <jogador>` abrem uma tela do Minecraft com o perfil de SkyBlock
do jogador. Não abre navegador e não usa servidor de terceiros do Skytop.

## O que ele precisa de você
Uma **chave de API do Hypixel sua** (developer.hypixel.net). Cole na própria tela (campo "Save key") ou use
`/pv key <chave>`. Prefira a tela: comandos digitados ficam no histórico do chat (seta para cima) deste computador.

* A chave fica em `config/skytop/hypixel-api-key.txt`, **fora** do `config.json` e dos backups.
* Só é enviada como cabeçalho `API-Key` para `api.hypixel.net` (o `SecureHttp` recusa cabeçalhos para qualquer
  outro host e os descarta em redirecionamentos). Nunca vai na URL.
* O `Redactor` mascara a chave em qualquer log ou mensagem. `/pv key clear` apaga o arquivo.
* Skytop **não lê** token de sessão, conta ou perfil de login do Minecraft (o `SecurityScan` bloqueia o código que tentasse).

## Fluxo de dados
1. Nome → UUID: `GET https://api.mojang.com/users/profiles/minecraft/<nome>` (público, sem login, só o nome vai).
2. Perfis: `GET https://api.hypixel.net/v2/skyblock/profiles?uuid=<uuid>` com a sua chave.
3. Tabela de níveis de skills: `GET https://api.hypixel.net/v2/resources/skyblock/skills` (público, cache de 24 h).
4. Resultados ficam **só na memória** (5 min por jogador; recarregar forçado no máximo a cada 10 s). Nada de perfil vai para o disco.

## Telas
Abas com ícones: Geral, Skills, Dungeons, Slayer, Equipment, Pets, Accessories. Troque de aba, de perfil
(barra de baixo) ou de jogador (campo + **Load Status**) sem fechar a tela.

* **Geral**: Info (Purse, Bank, Cookie Buff, SkyBlock Level, First Join, Skill Average, Fairy Souls, Net Worth),
  Skills, Slayer (Revenant, Tarantula, Sven, Voidgloom, Inferno, Riftstalker), Essence.
* Cartão do jogador: nível de SkyBlock e nome sobre o modelo. **Modelo 3D** só quando o jogador está carregado no
  mundo atual (o jogo já tem a skin dele); caso contrário, a **cabeça** com a skin obtida pelo próprio sistema de
  skins do jogo. Um corpo 3D de qualquer jogador exigiria carregar skins por conta própria; não foi implementado.
* Visual: fundo cinza-claro, painéis com borda e cabeçalho lilás, ícones de itens do Minecraft; o layout se
  adapta ao tamanho da janela (1 ou 2 colunas, rolagem com a roda do mouse).

## O que NÃO está implementado (dito com franqueza)
* **Net Worth**: não é calculado (exige preços e a avaliação de cada item). A tela mostra "not calculated".
* **Skill Average** usa 8 skills (sem Carpentry, Runecrafting e Social) e só aparece se a tabela de níveis carregou.
* **Pets**: mostra tipo, raridade, XP, item e se está ativo; o **nível do pet** não é calculado.
* **Accessories**: lista o que está na bolsa; **Magical Power** não é calculado.
* **Fairy Souls**: mostra a quantidade coletada, sem total máximo.
* Armadura/equipamento/acessórios dependem de o jogador ter a API de inventário ligada; senão a tela avisa.
* Dados escondidos pelas configurações de API do jogador aparecem como "hidden by API settings" ou "unknown".

## Tabelas embutidas (não vêm da API)
* XP do Catacombs/classes (níveis 1 a 50, soma 569 809 640; acima do 50 conta +200 milhões por nível).
* Limiares de nível de Slayer (zombie, spider, wolf, enderman, blaze, vampire).

Foram escritos de memória e só conferidos contra si mesmos nos testes (a soma do Catacombs bate com o total
conhecido). **Compare com uma fonte antes de confiar**; se estiver errado, o ajuste é em `LevelTables.java`.

## Campos lidos do JSON (conferidos em código aberto de outro viewer, não em resposta real)
`currencies.coin_purse`, `currencies.essence.<TIPO>.current`, `banking.balance` (do perfil),
`profile.first_join`, `profile.cookie_buff_active`, `profile.bank_account`, `leveling.experience` (nível = xp/100),
`fairy_soul.total_collected`, `player_data.experience.SKILL_*`, `slayer.slayer_bosses.<tipo>.xp` e
`boss_kills_tier_N` (N de 0), `dungeons.dungeon_types.{catacombs,master_catacombs}.experience`,
`dungeons.player_classes.<classe>.experience`, `pets_data.pets[]`, `inventory.inv_armor`,
`inventory.equipment_contents`, `inventory.bag_contents.talisman_bag` (base64 + gzip + NBT).
A ordem do equipamento (colar, capa, cinto, luvas) e da armadura (botas primeiro) é suposição baseada nesse formato.

## Estado dos testes
* Testado aqui (15 testes em `ProfileViewerTest`): parser com JSON de exemplo, leitor NBT (inclusive dados
  danificados), tabelas, textos dos painéis, armazenamento/mascaramento da chave, que a chave não entra em
  `config.json`/backups, regra de cabeçalhos do `SecureHttp`, cache, espaçamento de 10 s, erros 403/429/404.
* **Não testado**: nenhuma chamada real à Mojang ou ao Hypixel foi feita (sem rede/chave aqui), nenhuma resposta
  real foi usada, e a tela **nunca foi vista em jogo**. As chamadas de renderização
  (`InventoryScreen.extractEntityInInventoryFollowsMouse`, `PlayerFaceExtractor`, `PlayerSkinRenderCache`) foram
  conferidas só contra o índice de símbolos do Minecraft 26.2, não executadas. Se alguma falhar na compilação ou
  em jogo, a tela desiste do desenho do jogador (mostra "?") e o resto continua.

# Changelog

## Não lançado (interface central e comandos)
- **Profile Viewer em jogo**: `/pv <jogador>`, `/skytop pv <jogador>` e `/st pv <jogador>` abrem uma tela com abas (Geral, Skills, Dungeons, Slayer, Equipment, Pets, Accessories), cartão do jogador (nível, nome, cabeça ou modelo 3D quando carregado no mundo), botão Load Status e seletor de perfis. Usa a API do Hypixel com a **sua** chave (`/pv key <chave>` ou campo na tela; arquivo `hypixel-api-key.txt` fora do config/backups) e a Mojang só para nome→UUID. Não usa token de sessão nem servidor de terceiros. Net Worth, nível de pet e Magical Power **não** são calculados. Novo host permitido: `api.mojang.com`. `/pv` agora é registrado por padrão (`takeOverPv` passou a ligado). Veja `docs/PROFILE_VIEWER.md`. 15 testes novos (136 no total); a tela não foi vista em jogo e nenhuma chamada real de rede foi feita.
- O cartão "Visualizador de jogador" (abrir página no navegador) virou "Profile viewer"; o botão "Web" da tela mantém o link para SkyCrypt/Plancke.
- `/skytop` e `/st` (sem argumentos) abrem a interface central; `/skytop gui`, `/skytop dashboard` e `/skytop items` deixaram de existir (as telas continuam, abertas pelos cartões). `/skytop help` lista os comandos.
- Nova camada `core/actions/Actions`: cada operação (módulos, configurações, listas, HUD, Bazaar e flips, Slayer, Diana, waypoints, atalhos, visualizador de jogador, config e backups, doctor, segurança, atualização, verificação do jar, dados e cache) existe uma só vez e é chamada tanto pelos comandos quanto pela interface.
- Nova interface: hub com cartões e páginas HUD (criar, renomear, excluir, redefinir layouts; mostrar/ocultar/redefinir elementos), Bazaar (preços, itens rastreados, flips com histórico da sessão e holdings, resets), Slayer, Diana, Waypoints (coordenadas, minha posição), Visualizador de jogador (abre no navegador ou link no chat), Dados e cache, Config e backups (recarregar, resetar, restaurar), Diagnóstico (doctor, segurança, atualização, SHA-256 do jar).
- Ações destrutivas na interface pedem confirmação (excluir layout, resetar layout/flips/Slayer/Diana, limpar waypoints/cache/amostras, restaurar backup, resetar tudo). No chat continuam com `confirm` onde já existia.
- Feedback: linha de status verde/vermelha e estado "carregando" para atualização de preços, dados, atualização e hash do jar; botões ficam desativados enquanto a operação roda.
- Novo: renomear layout (`LayoutManager.rename`); histórico de trades da sessão e lista de holdings no rastreador de flips (`/skytop bazaar flip history`).
- Corrigido: URLs do repositório (releases, homepage, user agent) apontavam para `heartbrokxn/skytop`; agora `VictorHugoCSantos/Skytop`.

## 1.2-beta
- Primeira instalação: **todos os módulos opcionais começam DESLIGADOS**; mensagem de boas-vindas única e tela Dashboard (`/skytop dashboard`) explicando cada módulo.
- Novo: base de dados de itens (API pública de itens do Hypixel): leitura em streaming, validação por item, normalização, remoção de duplicados, índice de busca, fallback para a última cópia boa.
- Novo: navegador de itens (`/skytop items`): árvore hierárquica expansível com contagens, busca, filtros de raridade e grupo, grade paginada, painel de detalhes e itens relacionados.
- Novo: validação de itens em `/skytop bazaar add` (com sugestões de ids parecidos); só atua com o módulo ligado.
- Novo: Mayor (`/skytop mayor`) e alertas de Fire Sale (`/skytop firesale`), com deduplicação persistente.
- Novo: framework de detecção de ordens do Bazaar. **Inativo**: não há formatos de mensagem verificados; gravador local opcional de amostras (desligado por padrão). Veja `docs/BAZAAR_DETECTION.md`.
- Novo: cache persistente separado (`config/skytop/cache/`) com SHA-256, expiração, recuperação e último dado bom; `/skytop cache [refresh|clear]`.
- Config: versão de esquema 2 com migração automática da 1.x.
- Interna: `SecureHttp` com limite de tamanho por recurso; `FeedModule` reutilizável; `HttpFetcher` para testes.
- Novo: módulo Diana (rastreio por chat, corrente, criaturas, drops, lucro, alertas, 4 painéis de HUD, `/skytop diana`). Detecção por partículas: lógica pronta, **sem fonte de partículas** (precisa de mixin; veja `docs/DIANA.md`).
- Testes: 98 (48 novos). **Nada disso foi executado dentro do Minecraft.** Nenhum jar foi gerado neste ambiente.

## 1.1-beta
- Novo: rastreador de lucro de flips do Bazaar (`/skytop bazaar flip ...`), registro manual, imposto configurável, custo médio, persistência, painel de HUD próprio.
- Novo: módulo de aviso de inventário cheio (limiar e repetição configuráveis; só leitura).
- Otimização: HUD do Bazaar reaproveita as linhas até que dados/configuração mudem (antes refazia a formatação a cada frame).
- Novo visual: painéis e controles arredondados.
- Novo: leitura de números curtos (`1.5k`, `2m`) nos comandos de flip.
- Testes: 50 (13 novos). Nada disso foi testado em jogo.
- Referência de recursos: Skysoft (apenas ideias; sem código copiado).

## 1.0-beta
- Base: módulos, config, HUD/GUI, atalhos, Bazaar, Slayer, Waypoints, alertas, info, atualização segura (opt-in).

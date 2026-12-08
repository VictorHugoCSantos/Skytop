# Changelog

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

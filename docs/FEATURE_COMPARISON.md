# Comparação de recursos

Os mods de referência (SkyHanni, Skyblocker, SkyBlockAddons-like, etc.) foram estudados apenas em nível
de **funcionalidades e licenças**. Nenhum código foi copiado; tudo foi implementado de forma independente.
Respeite a licença de cada mod original ao usá-los (GPL/LGPL/MIT variam).

| Área | Skytop 1.2-beta | Fora do escopo da beta |
|---|---|---|
| Bazaar | Preços via API pública, HUD | Alertas de flip avançados |
| Slayer | Contador/estatísticas de sessão | Detecção avançada de boss |
| Waypoints | Locais, nomeados, distância | Compartilhamento (P2P 1.1+) |
| HUD | Editor com layouts | Dezenas de widgets dos mods grandes |
| Perfil | Links SkyCrypt/Plancke | Visualizador próprio |
| Dungeons, Mining, Fishing, Garden… | Não | Candidatos a 1.x |

## Referência: Skysoft (Akinsoft)
O Skysoft (LGPL-3.0, com partes LGPL-2.1 do SkyHanni) foi usado **somente como referência de ideias** a partir do que o README público descreve (rastreador de ordens/flips do Bazaar, aviso de inventário cheio). Nenhum código, texto ou recurso do Skysoft foi copiado; as implementações do Skytop são independentes e continuam sob MIT.
Diferenças: o rastreador de flips do Skytop é manual (não detecta ordens nem lê o jogo), e o aviso de inventário só lê a contagem de slots ocupados.
Não implementados de propósito: Auto-Sprint e Slot Binding (automação/vantagem em servidor), Item List e Storage Overlay (escopo grande, exigem mixins).

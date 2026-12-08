# Integração com APIs — 1.2-beta

Formatos conferidos em respostas reais obtidas por leitura das páginas públicas durante o desenvolvimento (não por
chamadas do jogo). Se o Hypixel mudar o formato, o parser rejeita a resposta e o mod continua com a última cópia boa.

| Endpoint | Campos usados | Observações |
|---|---|---|
| `GET /v2/resources/skyblock/items` | `success`, `lastUpdated`, `items[].id,name,material,tier,category,description,obtainment,npc_sell_price,skin,stats` | ~4 MB. `category` é opcional; chaves de `stats` variam em maiúsc./minúsc. (unificadas). Mínimo de 100 itens para aceitar a resposta. |
| `GET /v2/resources/skyblock/election` | `success`, `lastUpdated`, `mayor{key,name,perks[],minister{...,perk}}`, `current{year,candidates[]}` | `current` só existe com eleição aberta. |
| `GET /v2/skyblock/firesales` | `success`, `sales[].item_id,start,end,amount,price` | Lista pode ser vazia. |

- NEU-REPO é só referência de organização de dados (MIT); **nada** é baixado dele em tempo de execução.
- Nenhum endpoint exige chave. Chaves nunca são usadas.
- Atualização: cache em disco → só baixa se estiver vencido e se a atualização automática estiver ligada; falhas usam recuo de 1 a 15 min.

## Agrupamento da árvore de itens
A lista pública **não** tem rótulos como "mining/farming/fishing". A árvore usa o campo `category` quando existe
(Weapons, Armor, Equipment, Accessories, Tools, Reforging, Storage) e, nos itens sem categoria, agrupa por família
(primeira palavra do id com 8+ itens, ex.: `ENCHANTED_*`) ou "Miscellaneous". Não há agrupamento por atividade.

## Ícones
O ícone vem do campo `material` (nomes antigos do 1.8) convertido por uma tabela **parcial** de renomeações; sem
correspondência no registro do jogo aparece uma letra. Cabeças com skin personalizada **não** são renderizadas.

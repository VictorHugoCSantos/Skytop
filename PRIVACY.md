# Privacidade

Skytop não coleta nem envia dados de uso. Conexões de rede (somente HTTPS) e quando ocorrem:

| Host | Para quê | Quando |
|---|---|---|
| api.hypixel.net `/v2/skyblock/bazaar` | Preços do Bazaar (público, sem chave) | Módulo Bazaar ativo |
| api.hypixel.net `/v2/resources/skyblock/items` | Lista de itens (~4 MB; público, sem chave) | Navegador de itens ou Validação ligados; no máximo 1x por intervalo (padrão 24 h) |
| api.hypixel.net `/v2/resources/skyblock/election` | Mayor/ministro/eleição (público) | Módulo Mayor ligado |
| api.hypixel.net `/v2/skyblock/firesales` | Fire Sales (público) | Módulo Fire Sale ligado |
| api.github.com | Verificar nova versão | Módulo Updates ativo (padrão: desligado) |
| github.com, objects.githubusercontent.com, release-assets.githubusercontent.com | Metadados/checksums de release | Idem |

Links abertos só quando VOCÊ clica: sky.shiiyu.moe (SkyCrypt), plancke.io.

Dados locais: a configuração fica em `.minecraft/config/skytop/` (JSON, com backups). Não contém
tokens, senhas nem identificadores de conta. Waypoints e layouts ficam só no seu computador.

Cache de dados baixados: `.minecraft/config/skytop/cache/` (somente respostas públicas acima, com soma SHA-256).
Pode ser apagado a qualquer momento com `/skytop cache clear`.

Gravador de amostras do Bazaar (desligado por padrão): se você ligar `recordSamples`, linhas do chat que contenham
a palavra "Bazaar" (no máximo 100, 300 caracteres cada) são salvas em `cache/bazaar-chat-samples`. Ficam só no seu
computador, nunca são enviadas, e `/skytop orders clear` apaga. Tais linhas podem conter nomes de itens e valores.

# Segurança

## Princípios
1. **Nunca coletar o que não precisa.** O mod não lê, loga, grava nem transmite tokens de acesso/sessão
   do Minecraft nem credenciais Microsoft. Nenhum módulo acessa `Minecraft.getUser()`.
   `tools/SecurityScan.java` falha o build se esse acesso (ou arquivos de launcher) aparecer no código.
2. **Nunca pedimos senha da Microsoft.** Qualquer tela que peça isso não é do Skytop.
3. **Rede:** somente HTTPS, com lista de hosts permitidos, validação de certificado nunca desativada,
   redirecionamentos verificados manualmente, limites de tamanho e tempo.
4. **Sem telemetria.** Nada é enviado sobre você.
5. **Atualizações:** desligadas por padrão. Nada baixado é executado; o mod só verifica metadados e
   exibe o link. Integridade: SHA-256 e assinatura Ed25519 (JDK), apenas quando há chave pública publicada.
6. **Cripto:** nenhum algoritmo próprio. P2P (1.1+) usará protocolos estabelecidos (ver `docs/P2P_DESIGN.md`).

## Limites honestos
- Isto não torna seu computador ou conta imunes a malware. Um mod malicioso ou outro programa na sua
  máquina pode roubar tokens independentemente do Skytop. Baixe mods só de fontes confiáveis e confira checksums.
- Código beta não auditado por terceiros. Não há garantia de ausência de bugs.
- Uso em servidores: o mod não automatiza ações. Confira as regras do Hypixel; o autor não garante conformidade.

## Reportar vulnerabilidades
Abra um security advisory privado no repositório GitHub (aba Security). Não publique detalhes antes da correção.

## Adições da 1.2-beta
- Novos endpoints, todos públicos, sem chave e somente HTTPS na lista de hosts permitidos (api.hypixel.net): itens, eleição, Fire Sales.
- Cada recurso baixado tem limite de tamanho (itens 16 MB, demais 256–512 KB; teto absoluto 24 MB) e é analisado **antes** de ser salvo no cache; resposta inválida nunca substitui a última boa.
- O cache guarda SHA-256 e tamanho de cada arquivo; arquivo adulterado/corrompido é descartado.
- Nenhuma chave de API é pedida, lida ou guardada. Se você colou uma chave em algum lugar, gere outra.
- O gravador de amostras do Bazaar é local, limitado e desligado por padrão (veja PRIVACY.md).
- Nada novo lê tokens, sessão ou arquivos fora de `config/skytop/`.

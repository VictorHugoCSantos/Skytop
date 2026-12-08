# P2P (planejado para 1.1+, NÃO implementado)

Meta: compartilhar waypoints/layouts entre amigos sem servidor central confiável.
- Transporte: TLS 1.3 do JDK (JSSE) com autenticação mútua; chaves públicas dos pares fixadas (pinning) após troca manual de fingerprints.
- Sem criptografia própria; apenas primitivas e protocolos padrão do JDK.
- Desligado por padrão; consentimento explícito por par; limites de tamanho e taxa.
- Nunca transporta tokens/credenciais. Isto protege a comunicação, não torna o PC imune a malware.
Na 1.1-beta existem só as interfaces em `core/p2p`.

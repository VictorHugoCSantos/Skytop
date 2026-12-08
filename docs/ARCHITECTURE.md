# Arquitetura

Duas camadas em um só projeto:

- `core/` — Java puro, sem Minecraft. Módulos, configuração, HUD (modelo), atalhos, Bazaar, Slayer,
  Waypoints, notificações, integridade, HTTP seguro, interfaces P2P. Totalmente testado por JUnit
  com `FakePlatform`.
- `platform/` — camada fina que toca o Minecraft/Fabric: `McPlatform` (implementa a interface de
  plataforma), `SkytopClient` (entrypoint), `hud/*`, `command/SkytopCommands`, `screen/*`.

Pontos-chave:
- `SkytopCore` é a raiz de composição; módulos estendem `Module` e só assinam eventos quando ativos.
- `ModuleManager.guard` isola falhas: após 5 exceções o módulo é desligado e o usuário avisado.
- `ConfigManager`: escrita atômica, até 10 backups com timestamp, arquivo corrompido é movido e substituído por padrões.
- `SecureHttp`: HTTPS only, allowlist de hosts, limites.
- `Integrity`: SHA-256 e Ed25519 do JDK.
- `p2p/`: somente interfaces (1.1+).
- Sem mixins; só APIs públicas do Fabric.

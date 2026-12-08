# Detecção automática de ordens do Bazaar — estado e como completar

**Estado: INATIVA.** O framework existe e é testado, mas o registro de padrões verificados
(`core/bazaar/OrderPatterns.java`) está **vazio de propósito**. Não havia amostras reais de chat do Hypixel durante o
desenvolvimento, e inventar formatos de mensagem produziria resultados errados.

## O que existe
- `OrderPattern`: formato de mensagem + evento + **linha de amostra real** (o teste exige que cada padrão case com a própria amostra).
- `OrderDetector`: casa linhas de chat com os padrões; sem padrões, nunca casa.
- `SampleRecorder` + configuração `recordSamples` (desligada): guarda localmente até 100 linhas de chat que contenham "Bazaar".
- Comandos: `/skytop orders` (status), `/skytop orders samples`, `/skytop orders clear`.

## O que falta (precisa de você)
1. Ligue o módulo `bazaarorders` e a opção `recordSamples`.
2. Jogue normalmente: crie, preencha e cancele ordens, faça compra/venda instantânea.
3. Rode `/skytop orders samples` (ou abra `config/skytop/cache/bazaar-chat-samples`) e envie as linhas (revise antes: podem conter itens e valores).
4. Com linhas reais, cada formato vira um `OrderPattern` com grupos nomeados `item`, `amount`, `coins` e a linha como amostra.

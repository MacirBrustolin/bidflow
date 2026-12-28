# Notas de aprendizado

Cada passo de evolução do BidFlow tem um texto curto: o problema, as opções, a escolha, o que ela custa e um exercício.

1. [Base confiável](01-base-confiavel.md): o cluster Kind, probes, volumes, operadores e CI.
2. Kafka à prova de falhas, em partes:
   1. [O consumidor travado](02-1-consumidor-travado.md): novas tentativas, DLT e mensagens com erro.
   2. [O evento repetido](02-2-evento-repetido.md): entrega *at-least-once* e consumidor idempotente.
   3. [A ordem dos eventos](02-3-ordem-dos-eventos.md): chave, partição e uma só réplica publicando.
   4. [Seguir uma requisição](02-4-seguir-uma-requisicao.md): id de correlação do navegador ao último consumidor.
3. Segurança e concorrência, em partes:
   1. [A identidade de um serviço](03-1-identidade-do-servico.md): client credentials, papéis, Secret e Job.
   2. [Lances simultâneos](03-2-lances-simultaneos.md): atualização perdida e trava de linha no banco.
   3. [Cobrar uma vez só](03-3-pagamento-uma-vez.md): duas transações, chave de idempotência e resposta que não chega.
   4. [Quem pode ver o quê](03-4-quem-pode-ver.md): autorização por objeto, WebSocket e dados pessoais em eventos.
4. Arquitetura hexagonal e saga no lance, em partes:
   1. [Arquitetura hexagonal](04-1-arquitetura-hexagonal.md): núcleo, portas, adaptadores e um teste que protege o desenho.
   2. [A saga do lance](04-2-saga-do-lance.md): dois bancos, lance pendente e repetição segura.
   3. [A disputa de lances automáticos](04-3-disputa-automatica.md): calcular o resultado no domínio e testar por propriedades.
5. Redis e múltiplas réplicas, em partes:
   1. [Um limite para todas as réplicas](05-1-limite-compartilhado.md): estado fora do pod, janela deslizante e o que fazer sem o Redis.
   2. [O aviso que não chega](05-2-websocket-com-replicas.md): conexões abertas, pub/sub e sessão fixa no Ingress.
   3. [Quando reiniciar um pod](05-3-quando-reiniciar-um-pod.md): startup, readiness e liveness, cada uma com a sua pergunta.
   4. [Enxergar o cluster](05-4-metricas-do-cluster.md): como o Prometheus encontra os pods, atraso de consumidores e alertas.

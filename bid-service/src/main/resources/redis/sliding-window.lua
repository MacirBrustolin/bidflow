-- Janela deslizante: um conjunto ordenado por pessoa, com um item por lance e a hora como pontuação.
-- O Redis executa o script inteiro sem intercalar outros comandos, então duas réplicas nunca contam ao mesmo tempo.
--
-- KEYS[1]  conjunto da pessoa
-- ARGV     tamanho da janela em ms, máximo de lances na janela, id único deste lance
-- Devolve 1 se o lance pode seguir, ou 0 se passou do limite.
local window = tonumber(ARGV[1])

-- A hora vem do Redis, porque os relógios das réplicas podem ser diferentes.
local time = redis.call('TIME')
local now = time[1] * 1000 + math.floor(time[2] / 1000)

redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - window)
if redis.call('ZCARD', KEYS[1]) >= tonumber(ARGV[2]) then
    return 0
end
redis.call('ZADD', KEYS[1], now, ARGV[3])
-- Quem parou de dar lances some sozinho da memória.
redis.call('PEXPIRE', KEYS[1], window)
return 1

---@diagnostic disable: undefined-global
-- realiza a verificação e o incremento de forma atômica evitando que duas requisições passem pela verificação ao mesmo tempo e burle a regra da espera

-- KEYS[1] = a chave do limite do dia
-- ARGV[1] = agora (epoch, em segundos); ARGV[2] = o TTL da chave (segundos até o fim do dia + margem)
-- retorno: 0 = permitido; > 0 = segundos de espera; -1 = limite do dia atingido
local waits = {0, 60, 60, 300, 300, 3600, 60, 60, 300, 300}

local count = tonumber(redis.call('HGET', KEYS[1], 'count') or '0')
local last = tonumber(redis.call('HGET', KEYS[1], 'last') or '0')
local now = tonumber(ARGV[1])

if count >= #waits then
    return -1
end

local nextAllowed = last + waits[count + 1]

if count > 0 and now < nextAllowed then
    return nextAllowed - now
end

redis.call('HSET', KEYS[1], 'count', count + 1, 'last', now)
redis.call('EXPIRE', KEYS[1], tonumber(ARGV[2]))

return 0
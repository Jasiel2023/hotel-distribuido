-- KEYS: par cuenta-origen, origen. ARGV: capacidades y milisegundos por token.
-- Una sola ejecucion de Redis decide y descuenta ambos buckets; sin reloj de JVM.
local reloj = redis.call('TIME')
local ahora = tonumber(reloj[1]) * 1000 + math.floor(tonumber(reloj[2]) / 1000)

local function estado(clave, capacidad, intervalo)
    local anterior = redis.call('HMGET', clave, 'tokens', 'tiempo')
    if not anterior[1] then
        return capacidad
    end
    local transcurrido = math.max(0, ahora - tonumber(anterior[2]))
    return math.min(capacidad, tonumber(anterior[1]) + transcurrido / intervalo)
end

local capacidadPar = tonumber(ARGV[1])
local intervaloPar = tonumber(ARGV[2])
local capacidadOrigen = tonumber(ARGV[3])
local intervaloOrigen = tonumber(ARGV[4])
local par = estado(KEYS[1], capacidadPar, intervaloPar)
local origen = estado(KEYS[2], capacidadOrigen, intervaloOrigen)

if par < 1 or origen < 1 then
    local esperaPar = par < 1 and math.ceil((1 - par) * intervaloPar) or 0
    local esperaOrigen = origen < 1 and math.ceil((1 - origen) * intervaloOrigen) or 0
    return {0, math.max(1, esperaPar, esperaOrigen)}
end

local function consumir(clave, tokens, capacidad, intervalo)
    redis.call('HSET', clave, 'tokens', tostring(tokens - 1), 'tiempo', ahora)
    redis.call('PEXPIRE', clave, capacidad * intervalo + 1000)
end

consumir(KEYS[1], par, capacidadPar, intervaloPar)
consumir(KEYS[2], origen, capacidadOrigen, intervaloOrigen)
return {1, 0}

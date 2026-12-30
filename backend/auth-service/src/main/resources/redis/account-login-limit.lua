local current = redis.call('TIME')
local now = tonumber(current[1]) * 1000 + math.floor(tonumber(current[2]) / 1000)
local maximum = tonumber(ARGV[1])
local window = tonumber(ARGV[2])
local cooldown = tonumber(ARGV[3])

local blockedUntil = tonumber(redis.call('HGET', KEYS[1], 'blockedUntil')) or 0
if blockedUntil > now then
    return {0, blockedUntil - now}
end

local windowEnds = tonumber(redis.call('HGET', KEYS[1], 'windowEnds')) or 0
if windowEnds <= now then
    windowEnds = now + window
    redis.call('HSET', KEYS[1], 'count', 0, 'windowEnds', windowEnds, 'blockedUntil', 0)
    redis.call('PEXPIRE', KEYS[1], window)
end

local attempts = redis.call('HINCRBY', KEYS[1], 'count', 1)
if attempts > maximum then
    redis.call('HSET', KEYS[1], 'count', 0, 'windowEnds', 0, 'blockedUntil', now + cooldown)
    redis.call('PEXPIRE', KEYS[1], cooldown)
    return {0, cooldown}
end

return {1, windowEnds - now}

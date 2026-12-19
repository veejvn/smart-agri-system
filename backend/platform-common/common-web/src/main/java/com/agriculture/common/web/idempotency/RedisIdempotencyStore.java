package com.agriculture.common.web.idempotency;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

/**
 * Redis-backed IdempotencyStore using atomic SET NX EX semantics.
 */
public class RedisIdempotencyStore implements IdempotencyStore {

    private final StringRedisTemplate redisTemplate;

    public RedisIdempotencyStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryAcquire(String key, String requestHash, Duration ttl) {
        String encoded = encode(new IdempotencyRecord(IdempotencyStatus.IN_PROGRESS, requestHash, 0, "", ""));
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, encoded, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public Optional<IdempotencyRecord> find(String key) {
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(decode(raw));
    }

    @Override
    public void saveCompleted(String key, IdempotencyRecord record, Duration ttl) {
        redisTemplate.opsForValue().set(key, encode(record), ttl);
    }

    @Override
    public void release(String key) {
        redisTemplate.delete(key);
    }

    private static String encode(IdempotencyRecord record) {
        String ct = record.contentType() == null ? "" : record.contentType().replace("|", "");
        String body = record.responseBodyBase64() == null ? "" : record.responseBodyBase64();
        return record.status().name() + "|" + record.requestHash() + "|" + record.httpStatus() + "|" + ct + "|" + body;
    }

    private static IdempotencyRecord decode(String raw) {
        String[] parts = raw.split("\\|", 5);
        if (parts.length < 5) {
            return null;
        }
        return new IdempotencyRecord(
                IdempotencyStatus.valueOf(parts[0]),
                parts[1],
                Integer.parseInt(parts[2]),
                parts[3].isEmpty() ? null : parts[3],
                parts[4].isEmpty() ? null : parts[4]
        );
    }
}

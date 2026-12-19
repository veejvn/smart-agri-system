package com.agriculture.common.web.idempotency;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class RedisIdempotencyStoreTest {

    @Test
    void acquiresSavesDecodesAndReleasesCompletedRecord() {
        FakeStringRedisTemplate template = new FakeStringRedisTemplate();
        RedisIdempotencyStore store = new RedisIdempotencyStore(template);

        Duration ttl = Duration.ofSeconds(60);
        assertThat(store.tryAcquire("k1", "hash123", ttl)).isTrue();
        assertThat(store.tryAcquire("k1", "hash123", ttl)).isFalse();
        assertThat(template.lastTtl.get()).isEqualTo(ttl);

        IdempotencyRecord completed = new IdempotencyRecord(
                IdempotencyStatus.COMPLETED, "hash123", 201, "application/json", "eyJpZCI6MX0=");
        store.saveCompleted("k1", completed, ttl);
        assertThat(template.data.get("k1"))
                .isEqualTo("COMPLETED|hash123|201|application/json|eyJpZCI6MX0=");
        assertThat(template.lastTtl.get()).isEqualTo(ttl);

        Optional<IdempotencyRecord> loaded = store.find("k1");
        assertThat(loaded).contains(completed);

        store.release("k1");
        assertThat(store.find("k1")).isEmpty();
    }

    static class FakeStringRedisTemplate extends StringRedisTemplate {
        final Map<String, String> data = new ConcurrentHashMap<>();
        final AtomicReference<Duration> lastTtl = new AtomicReference<>();

        @SuppressWarnings("unchecked")
        private final ValueOperations<String, String> valueOps = (ValueOperations<String, String>) Proxy.newProxyInstance(
                ValueOperations.class.getClassLoader(),
                new Class<?>[]{ValueOperations.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setIfAbsent" -> {
                        String key = (String) args[0];
                        String value = (String) args[1];
                        if (args.length >= 3 && args[2] instanceof Duration d) {
                            lastTtl.set(d);
                        }
                        yield data.putIfAbsent(key, value) == null;
                    }
                    case "set" -> {
                        String key = (String) args[0];
                        String value = (String) args[1];
                        if (args.length >= 3 && args[2] instanceof Duration d) {
                            lastTtl.set(d);
                        }
                        data.put(key, value);
                        yield null;
                    }
                    case "get" -> data.get((String) args[0]);
                    default -> throw new UnsupportedOperationException("Unexpected call: " + method.getName());
                }
        );

        @Override
        public ValueOperations<String, String> opsForValue() {
            return valueOps;
        }

        @Override
        public Boolean delete(String key) {
            return data.remove(key) != null;
        }
    }
}

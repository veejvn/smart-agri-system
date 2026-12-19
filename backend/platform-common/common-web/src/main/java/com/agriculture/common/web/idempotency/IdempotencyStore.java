package com.agriculture.common.web.idempotency;

import java.time.Duration;
import java.util.Optional;

public interface IdempotencyStore {
    boolean tryAcquire(String key, String requestHash, Duration ttl);

    Optional<IdempotencyRecord> find(String key);

    void saveCompleted(String key, IdempotencyRecord record, Duration ttl);

    void release(String key);
}

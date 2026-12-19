package com.agriculture.common.core;

import java.time.Instant;
import java.util.UUID;

/**
 * Standard event envelope for asynchronous Kafka messaging.
 */
public record DomainEvent<T>(
        String eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        String traceId,
        T payload
) {
    public static <T> DomainEvent<T> create(String eventType, int schemaVersion, String traceId, T payload) {
        return new DomainEvent<>(
                UUID.randomUUID().toString(),
                eventType,
                schemaVersion,
                Instant.now(),
                traceId,
                payload
        );
    }
}

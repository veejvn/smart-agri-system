package com.agriculture.common.messaging;

/**
 * Persistence contract for tracking consumed Kafka event IDs to guarantee idempotent handling.
 */
@FunctionalInterface
public interface ProcessedEventStore {
    boolean tryMarkProcessed(String eventId, String consumerGroup);
}

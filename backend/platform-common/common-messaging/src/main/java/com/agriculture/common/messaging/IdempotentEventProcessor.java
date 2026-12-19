package com.agriculture.common.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Executes event consumer actions at most once per (consumerGroup, eventId).
 */
public class IdempotentEventProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(IdempotentEventProcessor.class);

    private final ProcessedEventStore processedEventStore;

    public IdempotentEventProcessor(ProcessedEventStore processedEventStore) {
        this.processedEventStore = processedEventStore;
    }

    public boolean processOnce(String eventId, String consumerGroup, Runnable action) {
        if (eventId == null || eventId.isBlank()) {
            action.run();
            return true;
        }
        if (!processedEventStore.tryMarkProcessed(eventId, consumerGroup)) {
            LOGGER.warn("Skipping duplicate Kafka event [eventId={}, group={}]", eventId, consumerGroup);
            return false;
        }
        action.run();
        return true;
    }
}

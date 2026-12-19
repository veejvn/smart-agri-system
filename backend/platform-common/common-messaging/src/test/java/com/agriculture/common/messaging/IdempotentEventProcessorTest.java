package com.agriculture.common.messaging;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotentEventProcessorTest {

    @Test
    void processesEventOnceAndSkipsDuplicates() {
        Set<String> seen = ConcurrentHashMap.newKeySet();
        ProcessedEventStore store = (eventId, group) -> seen.add(group + ":" + eventId);
        IdempotentEventProcessor processor = new IdempotentEventProcessor(store);
        AtomicInteger counter = new AtomicInteger(0);

        boolean first = processor.processOnce("evt-1", "notification-group", counter::incrementAndGet);
        boolean second = processor.processOnce("evt-1", "notification-group", counter::incrementAndGet);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(counter.get()).isEqualTo(1);
    }
}

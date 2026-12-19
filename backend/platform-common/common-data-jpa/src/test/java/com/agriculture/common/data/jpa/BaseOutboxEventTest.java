package com.agriculture.common.data.jpa;

import jakarta.persistence.Version;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class BaseOutboxEventTest {

    @Test
    void baseAuditableEntityDeclaresOptimisticVersionField() throws Exception {
        Field versionField = BaseAuditableEntity.class.getDeclaredField("version");
        assertThat(versionField.isAnnotationPresent(Version.class)).isTrue();
    }

    @Test
    void outboxEventTransitionsPendingRetryFailedAndSent() {
        TestOutboxEvent event = new TestOutboxEvent();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isZero();

        event.markRetryFailed("broker timeout", 2);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getLastError()).isEqualTo("broker timeout");

        event.markRetryFailed("broker still down", 2);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(event.getRetryCount()).isEqualTo(2);

        event.markSent();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(event.getPublishedAt()).isNotNull();
    }

    static class TestOutboxEvent extends BaseOutboxEvent {
    }
}

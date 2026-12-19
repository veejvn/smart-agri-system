package com.agriculture.common.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;

import static org.assertj.core.api.Assertions.assertThat;

class CommonKafkaAutoConfigurationTest {

    @Test
    void createsDefaultErrorHandlerWithDltRecovererAndBackoff() {
        CommonKafkaAutoConfiguration config = new CommonKafkaAutoConfiguration();
        KafkaErrorHandlingProperties properties = new KafkaErrorHandlingProperties();
        KafkaTemplate<Object, Object> template = new KafkaTemplate<>(() -> null);

        CommonErrorHandler errorHandler = config.kafkaCommonErrorHandler(template, properties);

        assertThat(errorHandler).isInstanceOf(DefaultErrorHandler.class);
        assertThat(KafkaMessagingConstants.DLT_SUFFIX).isEqualTo(".DLT");
        assertThat(KafkaMessagingConstants.TRUSTED_PACKAGES)
                .isNotEqualTo("*")
                .contains("com.agriculture.common.core");
    }
}

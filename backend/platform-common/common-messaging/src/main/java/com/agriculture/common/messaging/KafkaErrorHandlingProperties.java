package com.agriculture.common.messaging;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.kafka.error-handling")
public class KafkaErrorHandlingProperties {
    private long initialIntervalMs = 1000L;
    private double multiplier = 2.0;
    private long maxIntervalMs = 10000L;
    private int maxAttempts = 3;
}

package com.agriculture.common.messaging;

public final class KafkaMessagingConstants {
    public static final String TRUSTED_PACKAGES =
            "com.agriculture.common.core,com.agriculture.common.messaging,com.agriculture.weather,com.agriculture.crop,com.agriculture.notification";
    public static final String DLT_SUFFIX = ".DLT";

    private KafkaMessagingConstants() {
    }
}

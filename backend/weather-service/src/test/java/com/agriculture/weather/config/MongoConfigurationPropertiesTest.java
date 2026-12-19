package com.agriculture.weather.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.mongodb.autoconfigure.MongoProperties;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MongoConfigurationPropertiesTest {

    @Test
    void bindsSpringMongodbUriWithoutDeprecatedProperty() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"));

        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test-overrides", Map.of(
                "MONGO_USER", "testuser",
                "MONGO_PASSWORD", "testpass",
                "MONGO_HOST", "mongo-host"
        )));
        String after = "test-overrides";
        for (PropertySource<?> source : sources) {
            env.getPropertySources().addAfter(after, source);
            after = source.getName();
        }

        MongoProperties properties = Binder.get(env)
                .bindOrCreate("spring.mongodb", MongoProperties.class);

        assertThat(env.getProperty("spring.data.mongodb.uri")).isNull();
        assertThat(properties.getUri())
                .isEqualTo("mongodb://testuser:testpass@mongo-host:27017/weather_db?authSource=admin");
        assertThat(properties.getMongoClientDatabase()).isEqualTo("weather_db");
    }
}

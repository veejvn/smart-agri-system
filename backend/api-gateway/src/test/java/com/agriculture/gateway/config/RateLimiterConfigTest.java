package com.agriculture.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterConfigTest {

    private final RateLimiterConfig config = new RateLimiterConfig();
    private final KeyResolver ipKeyResolver = config.ipKeyResolver();
    private final KeyResolver userKeyResolver = config.userKeyResolver();

    @Test
    void ipKeyResolverUsesFirstForwardedForIpWhenPresent() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .header("X-Forwarded-For", "203.0.113.10, 10.0.0.1")
                        .remoteAddress(new InetSocketAddress("127.0.0.1", 8080))
                        .build());

        String key = ipKeyResolver.resolve(exchange).block();

        assertThat(key).isEqualTo("ip:203.0.113.10");
    }

    @Test
    void ipKeyResolverFallsBackToRemoteAddress() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login")
                        .remoteAddress(new InetSocketAddress("192.168.1.25", 5000))
                        .build());

        String key = ipKeyResolver.resolve(exchange).block();

        assertThat(key).isEqualTo("ip:192.168.1.25");
    }

    @Test
    void ipKeyResolverFallsBackToUnknownWhenNoIpAvailable() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/auth/login").build());

        String key = ipKeyResolver.resolve(exchange).block();

        assertThat(key).isEqualTo("ip:unknown");
    }

    @Test
    void userKeyResolverPrefersAuthenticatedUserIdHeader() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users/profile")
                        .header("X-User-Id", "42")
                        .header("X-Forwarded-For", "203.0.113.10")
                        .build());

        String key = userKeyResolver.resolve(exchange).block();

        assertThat(key).isEqualTo("user:42");
    }

    @Test
    void userKeyResolverFallsBackToClientIpWhenUserIdMissing() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/users/profile")
                        .header("X-Forwarded-For", "203.0.113.99")
                        .build());

        String key = userKeyResolver.resolve(exchange).block();

        assertThat(key).isEqualTo("ip:203.0.113.99");
    }
}

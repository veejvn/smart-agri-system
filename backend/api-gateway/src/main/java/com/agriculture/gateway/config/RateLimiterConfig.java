package com.agriculture.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetAddress;
import java.net.InetSocketAddress;

/**
 * Defines Redis rate-limiting key resolvers for public and authenticated routes.
 */
@Configuration
public class RateLimiterConfig {

    private static final String X_FORWARDED_FOR = "X-Forwarded-For";
    private static final String X_USER_ID = "X-User-Id";

    /**
     * Resolves rate-limit bucket key by client IP address for public authentication routes.
     */
    @Bean("ipKeyResolver")
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just("ip:" + resolveClientIp(exchange));
    }

    /**
     * Resolves rate-limit bucket key by verified user ID, falling back to client IP.
     */
    @Bean("userKeyResolver")
    @Primary
    public KeyResolver userKeyResolver() {
        return exchange -> {
            String userId = exchange.getRequest().getHeaders().getFirst(X_USER_ID);
            if (userId != null && !userId.isBlank()) {
                return Mono.just("user:" + userId.trim());
            }
            return Mono.just("ip:" + resolveClientIp(exchange));
        };
    }

    private static String resolveClientIp(ServerWebExchange exchange) {
        String forwardedFor = exchange.getRequest().getHeaders().getFirst(X_FORWARDED_FOR);
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String firstIp = forwardedFor.split(",")[0].trim();
            if (!firstIp.isEmpty()) {
                return firstIp;
            }
        }

        InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        if (remoteAddress != null) {
            InetAddress address = remoteAddress.getAddress();
            if (address != null) {
                return address.getHostAddress();
            }
            if (remoteAddress.getHostString() != null && !remoteAddress.getHostString().isBlank()) {
                return remoteAddress.getHostString();
            }
        }

        return "unknown";
    }
}

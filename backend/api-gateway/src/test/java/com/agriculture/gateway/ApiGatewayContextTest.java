package com.agriculture.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "APP_JWT_SECRET=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                "CORS_ALLOWED_ORIGINS=http://localhost:3000",
                "EUREKA_USER=eureka",
                "EUREKA_PASSWORD=eureka",
                "EUREKA_HOST=localhost",
                "eureka.client.enabled=false",
                "eureka.client.register-with-eureka=false",
                "eureka.client.fetch-registry=false",
                "management.health.redis.enabled=false",
                "management.endpoint.health.validate-group-membership=false"
        }
)
class ApiGatewayContextTest {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void loadsExplicitProductionRoutes() {
        List<String> routeIds = routeLocator.getRoutes()
                .map(Route::getId)
                .collectList()
                .block();

        assertThat(routeIds).containsExactlyInAnyOrder(
                "auth-public",
                "auth-protected",
                "user-service"
        );
    }
}

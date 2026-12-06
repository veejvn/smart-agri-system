# Phase 1: Edge & Infra Base (Redis + API Gateway) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Đưa Redis 7 vào hạ tầng Compose/CI và nâng cấp `api-gateway` với Rate Limiting phân tầng (IP vs `X-User-Id`), HTTP Timeouts, Circuit Breaker Fallback (`ProblemDetail` 503), `GET`-only Retry an toàn, tắt `discovery.locator` mặc định và Graceful Shutdown.

**Architecture:** `JwtAuthenticationGlobalFilter` (`Ordered.HIGHEST_PRECEDENCE`) làm sạch header `X-User-*` và tiêm danh tính đã xác thực trước khi `RequestRateLimiter` chạy `KeyResolver`. Các route được khai báo tường minh theo 3 nhóm (`auth-public`, `auth-protected`, `user-service`) kết hợp Resilience4j Circuit Breaker forward nội bộ tới `GatewayFallbackController` trả lỗi chuẩn RFC 7807 `ProblemDetail`.

**Tech Stack:** Spring Boot `4.1.1`, Java `25`, Spring Cloud `2025.1.3` (Gateway Server WebFlux, LoadBalancer, Reactive Redis, Reactor Resilience4j), Redis 7 Alpine, JUnit 5 + `WebTestClient`.

**Spec Reference:** [Phase 1 Design Specification](../specs/2026-12-06-phase1-edge-infra-gateway-design.md) & [Backend Production Architecture](../../architecture/backend-production-architecture.md) (Mục 4.9, 4.10 & Phase 1).

---

## File Structure

### Files to Create
- `backend/api-gateway/src/main/java/com/agriculture/gateway/config/RateLimiterConfig.java`: Định nghĩa `ipKeyResolver` và `@Primary userKeyResolver`.
- `backend/api-gateway/src/main/java/com/agriculture/gateway/controller/GatewayFallbackController.java`: Endpoint nội bộ `/fallback/{service}` trả về HTTP 503 dạng RFC 7807 `ProblemDetail`.
- `backend/api-gateway/src/test/java/com/agriculture/gateway/config/RateLimiterConfigTest.java`: Unit test cho `ipKeyResolver` và `userKeyResolver`.
- `backend/api-gateway/src/test/java/com/agriculture/gateway/controller/GatewayFallbackControllerTest.java`: `WebTestClient` test cho `GatewayFallbackController`.
- `backend/api-gateway/src/test/java/com/agriculture/gateway/ApiGatewayContextTest.java`: Context & RouteLocator wiring test cho `application.yml`.

### Files to Modify
- `docker-compose.yml`: Thêm `redis` service vào `backend-net`; gắn `depends_on` và biến môi trường `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` cho `api-gateway`.
- `deploy/compose/compose.prod.yml`: Thêm `redis` service (kèm volume `redis-data`) vào `backend` network; gắn `depends_on` và biến môi trường Redis cho `api-gateway`.
- `.env.example`: Thêm `REDIS_PASSWORD=change_me`.
- `deploy/compose/.env.example`: Thêm `REDIS_PASSWORD=`.
- `.github/workflows/ci.yml`: Thêm `REDIS_PASSWORD` vào job `compose-config` và env mặc định cho job `backend` nếu cần.
- `backend/api-gateway/pom.xml`: Thêm `spring-boot-starter-data-redis-reactive`, `spring-cloud-starter-circuitbreaker-reactor-resilience4j`, và `spring-boot-starter-webflux-test` (test scope).
- `backend/api-gateway/src/main/resources/application.yml`: Cấu hình Redis, HTTP client timeouts, tắt `discovery.locator` mặc định, 3 routes tường minh với `RequestRateLimiter`/`CircuitBreaker`/`Retry`, Resilience4j, graceful shutdown và Redis readiness probe.

---

### Task 1: Thêm Redis 7 vào Hạ tầng Compose, `.env.example` và CI Validation

**Files:**
- Modify: `docker-compose.yml`
- Modify: `deploy/compose/compose.prod.yml`
- Modify: `.env.example`
- Modify: `deploy/compose/.env.example`
- Modify: `.github/workflows/ci.yml:193-206`

- [ ] **Step 1: Cập nhật `.env.example` và `deploy/compose/.env.example`**

Thêm vào cuối `.env.example`:
```env
# Redis password used by api-gateway (rate limiting) and internal caches
REDIS_PASSWORD=change_me
```

Thêm vào `deploy/compose/.env.example` (sau `APP_JWT_SECRET` / `CORS_ALLOWED_ORIGINS`):
```env
# Redis password used internally on the backend network
REDIS_PASSWORD=
```

- [ ] **Step 2: Thêm `redis` và cập nhật `api-gateway` trong `docker-compose.yml`**

Thêm khối `redis` vào mục `services:` (trên `discovery-service`):
```yaml
  redis:
    image: redis:7-alpine
    command:
      - redis-server
      - --requirepass
      - ${REDIS_PASSWORD:-dev_redis_password}
      - --maxmemory
      - 128mb
      - --maxmemory-policy
      - allkeys-lru
    healthcheck:
      test: ["CMD-SHELL", "redis-cli -a \"$$REDIS_PASSWORD\" ping | grep -q PONG"]
      interval: 10s
      timeout: 5s
      retries: 5
    environment:
      - REDIS_PASSWORD=${REDIS_PASSWORD:-dev_redis_password}
    networks:
      - backend-net
```

Cập nhật khối `api-gateway` trong `docker-compose.yml`:
```yaml
  api-gateway:
    build:
      context: ./backend
      dockerfile: api-gateway/Dockerfile
    ports:
      - "8080:8080"
    depends_on:
      discovery-service:
        condition: service_healthy
      redis:
        condition: service_healthy
    environment:
      - EUREKA_HOST=discovery-service
      - EUREKA_USER=${EUREKA_USER:-eureka}
      - EUREKA_PASSWORD=${EUREKA_PASSWORD:-eureka}
      - APP_JWT_SECRET=${JWT_SECRET}
      - CORS_ALLOWED_ORIGINS=${CORS_ALLOWED_ORIGINS:-http://localhost:3000}
      - REDIS_HOST=redis
      - REDIS_PORT=6379
      - REDIS_PASSWORD=${REDIS_PASSWORD:-dev_redis_password}
    networks:
      - backend-net
      - agriculture-net
```
*(Lưu ý: giữ nguyên các phần đã có trong `docker-compose.yml`, đảm bảo `discovery-service` cũng có `healthcheck` hoặc giữ `depends_on: discovery-service` nếu `discovery-service` trong `docker-compose.yml` chưa có `healthcheck`; kiểm tra kỹ trước khi dùng `condition: service_healthy` trên `discovery-service` — trong `docker-compose.yml` gốc `discovery-service` hiện dùng `depends_on: - discovery-service`, nên giữ `discovery-service: condition: service_started` hoặc thêm `redis: condition: service_healthy` như sau:)*
```yaml
    depends_on:
      discovery-service:
        condition: service_started
      redis:
        condition: service_healthy
```

- [ ] **Step 3: Thêm `redis` và cập nhật `api-gateway` trong `deploy/compose/compose.prod.yml`**

Thêm `redis` vào `services:` và `redis-data:` vào `volumes:` của `deploy/compose/compose.prod.yml`:
```yaml
  redis:
    image: redis:7-alpine
    restart: unless-stopped
    command:
      - redis-server
      - --requirepass
      - "${REDIS_PASSWORD:?Set REDIS_PASSWORD in deploy/compose/.env}"
      - --maxmemory
      - 128mb
      - --maxmemory-policy
      - allkeys-lru
    environment:
      REDIS_PASSWORD: "${REDIS_PASSWORD:?Set REDIS_PASSWORD in deploy/compose/.env}"
    volumes:
      - redis-data:/data
    networks:
      - backend
    healthcheck:
      test: ["CMD-SHELL", "redis-cli -a \"$$REDIS_PASSWORD\" ping | grep -q PONG"]
      interval: 10s
      timeout: 5s
      retries: 6
      start_period: 10s
```

Cập nhật `api-gateway` trong `deploy/compose/compose.prod.yml`:
```yaml
  api-gateway:
    image: "${IMAGE_PREFIX:?Set IMAGE_PREFIX in deploy/compose/.env}/api-gateway:${IMAGE_TAG:?Set IMAGE_TAG to a full commit SHA}"
    restart: unless-stopped
    environment:
      EUREKA_HOST: discovery-service
      EUREKA_USER: "${EUREKA_USER:?Set EUREKA_USER in deploy/compose/.env}"
      EUREKA_PASSWORD: "${EUREKA_PASSWORD:?Set EUREKA_PASSWORD in deploy/compose/.env}"
      APP_JWT_SECRET: "${APP_JWT_SECRET:?Set APP_JWT_SECRET in deploy/compose/.env}"
      CORS_ALLOWED_ORIGINS: "${CORS_ALLOWED_ORIGINS:?Set CORS_ALLOWED_ORIGINS in deploy/compose/.env}"
      REDIS_HOST: redis
      REDIS_PORT: "6379"
      REDIS_PASSWORD: "${REDIS_PASSWORD:?Set REDIS_PASSWORD in deploy/compose/.env}"
    depends_on:
      discovery-service:
        condition: service_healthy
      auth-service:
        condition: service_healthy
      user-service:
        condition: service_healthy
      redis:
        condition: service_healthy
```
Và thêm `redis-data:` dưới `volumes:`.

- [ ] **Step 4: Cập nhật `REDIS_PASSWORD` trong job `compose-config` của `.github/workflows/ci.yml`**

Thêm `REDIS_PASSWORD=ci_only_redis_password` vào block `cat > "$env_file" <<'EOF'` (khoảng dòng 203 của `.github/workflows/ci.yml`):
```yaml
          CORS_ALLOWED_ORIGINS=https://frontend.example.invalid
          REDIS_PASSWORD=ci_only_redis_password
          GATEWAY_BIND_ADDRESS=127.0.0.1
          GATEWAY_HOST_PORT=8080
```

- [ ] **Step 5: Kiểm chứng cấu hình Docker Compose**

Run (PowerShell):
```powershell
docker compose config --quiet
```
Expected: Thoát mã `0`.

Run (PowerShell — validate `compose.prod.yml`):
```powershell
$tmp = New-TemporaryFile; @"
IMAGE_PREFIX=ghcr.io/example/smart-agri-system
IMAGE_TAG=0123456789abcdef0123456789abcdef01234567
AUTH_DB_USER=ci_auth
AUTH_DB_PASSWORD=ci_auth_pw
USER_DB_USER=ci_user
USER_DB_PASSWORD=ci_user_pw
EUREKA_USER=ci_eureka
EUREKA_PASSWORD=ci_eureka_pw
APP_JWT_SECRET=Y2ktb25seS1qd3Qta2V5LWF0LWxlYXN0LTMyLWJ5dGVzLWxvbmc=
CORS_ALLOWED_ORIGINS=https://frontend.example.invalid
REDIS_PASSWORD=ci_redis_pw
GATEWAY_BIND_ADDRESS=127.0.0.1
GATEWAY_HOST_PORT=8080
"@ | Set-Content -Path $tmp -Encoding UTF8; docker compose --env-file $tmp -f deploy/compose/compose.prod.yml config --quiet; $code = $LASTEXITCODE; Remove-Item $tmp -Force; exit $code
```
Expected: Thoát mã `0`.

- [ ] **Step 6: Commit Redis infrastructure changes**

```powershell
git add docker-compose.yml deploy/compose/compose.prod.yml .env.example deploy/compose/.env.example .github/workflows/ci.yml
git commit -m "ops(infra): add Redis 7 service and env config for API Gateway"
```

---

### Task 2: Bổ sung Dependencies cho `api-gateway`

**Files:**
- Modify: `backend/api-gateway/pom.xml`

- [ ] **Step 1: Cập nhật `backend/api-gateway/pom.xml`**

Thêm 3 dependencies vào `<dependencies>` của `backend/api-gateway/pom.xml` (`spring-boot-starter-data-redis-reactive`, `spring-cloud-starter-circuitbreaker-reactor-resilience4j`, `spring-boot-starter-webflux-test`):
```xml
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-redis-reactive</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-circuitbreaker-reactor-resilience4j</artifactId>
    </dependency>
```
Và ở phần test dependencies:
```xml
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webflux-test</artifactId>
      <scope>test</scope>
    </dependency>
```

- [ ] **Step 2: Kiểm tra Maven compile**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -am test-compile
```
Expected: `BUILD SUCCESS`.

- [ ] **Step 3: Commit `api-gateway/pom.xml`**

```powershell
git add backend/api-gateway/pom.xml
git commit -m "build(gateway): add reactive redis, resilience4j circuit breaker and webflux test deps"
```

---

### Task 3: Triển khai `RateLimiterConfig` theo TDD

**Files:**
- Create: `backend/api-gateway/src/test/java/com/agriculture/gateway/config/RateLimiterConfigTest.java`
- Create: `backend/api-gateway/src/main/java/com/agriculture/gateway/config/RateLimiterConfig.java`

- [ ] **Step 1: Viết failing test `RateLimiterConfigTest.java`**

```java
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
```

- [ ] **Step 2: Chạy test để xác nhận FAIL (chưa có `RateLimiterConfig`)**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -Dtest=RateLimiterConfigTest test
```
Expected: Compilation failure (`cannot find symbol: class RateLimiterConfig`).

- [ ] **Step 3: Cài đặt `RateLimiterConfig.java`**

```java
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
```

- [ ] **Step 4: Chạy `RateLimiterConfigTest` xác nhận PASS**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -Dtest=RateLimiterConfigTest test
```
Expected: `Tests run: 5, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

- [ ] **Step 5: Commit `RateLimiterConfig` và test**

```powershell
git add backend/api-gateway/src/main/java/com/agriculture/gateway/config/RateLimiterConfig.java backend/api-gateway/src/test/java/com/agriculture/gateway/config/RateLimiterConfigTest.java
git commit -m "feat(gateway): add IP and user-based Redis rate limiter key resolvers"
```

---

### Task 4: Triển khai `GatewayFallbackController` theo TDD

**Files:**
- Create: `backend/api-gateway/src/test/java/com/agriculture/gateway/controller/GatewayFallbackControllerTest.java`
- Create: `backend/api-gateway/src/main/java/com/agriculture/gateway/controller/GatewayFallbackController.java`

- [ ] **Step 1: Viết failing test `GatewayFallbackControllerTest.java`**

```java
package com.agriculture.gateway.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

@WebFluxTest(controllers = GatewayFallbackController.class)
class GatewayFallbackControllerTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void returns503ProblemDetailOnGetFallback() {
        webTestClient.get()
                .uri("/fallback/user-service")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.title").isEqualTo("Service Unavailable")
                .jsonPath("$.service").isEqualTo("user-service")
                .jsonPath("$.detail").isEqualTo("The user-service is currently unavailable. Please try again later.")
                .jsonPath("$.timestamp").isNotEmpty();
    }

    @Test
    void returns503ProblemDetailOnPostFallback() {
        webTestClient.post()
                .uri("/fallback/auth-service")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE)
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.service").isEqualTo("auth-service");
    }
}
```

- [ ] **Step 2: Chạy test để xác nhận FAIL (chưa có `GatewayFallbackController`)**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -Dtest=GatewayFallbackControllerTest test
```
Expected: Compilation failure (`cannot find symbol: class GatewayFallbackController`).

- [ ] **Step 3: Cài đặt `GatewayFallbackController.java`**

```java
package com.agriculture.gateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.Instant;

/**
 * Handles internal circuit-breaker fallbacks for downstream services.
 */
@RestController
public class GatewayFallbackController {

    @RequestMapping("/fallback/{service}")
    public Mono<ResponseEntity<ProblemDetail>> fallback(@PathVariable String service) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "The " + service + " is currently unavailable. Please try again later.");
        problem.setTitle("Service Unavailable");
        problem.setProperty("service", service);
        problem.setProperty("timestamp", Instant.now().toString());

        return Mono.just(ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem));
    }
}
```

- [ ] **Step 4: Chạy `GatewayFallbackControllerTest` xác nhận PASS**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -Dtest=GatewayFallbackControllerTest test
```
Expected: `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
*(Lưu ý: Nếu Spring Boot 4.1.1 đặt `@WebFluxTest` ở package khác với `org.springframework.boot.webflux.test.autoconfigure.WebFluxTest`, kiểm tra package import thực tế từ `spring-boot-starter-webflux-test` hoặc dùng `WebTestClient.bindToController(new GatewayFallbackController()).build()` làm unit test nhanh không cần load slice).*

- [ ] **Step 5: Commit `GatewayFallbackController` và test**

```powershell
git add backend/api-gateway/src/main/java/com/agriculture/gateway/controller/GatewayFallbackController.java backend/api-gateway/src/test/java/com/agriculture/gateway/controller/GatewayFallbackControllerTest.java
git commit -m "feat(gateway): add RFC 7807 ProblemDetail circuit breaker fallback controller"
```

---

### Task 5: Cập nhật `backend/api-gateway/src/main/resources/application.yml`

**Files:**
- Modify: `backend/api-gateway/src/main/resources/application.yml`

- [ ] **Step 1: Cập nhật toàn bộ `backend/api-gateway/src/main/resources/application.yml`**

```yaml
server:
  port: ${PORT:8080}
  shutdown: graceful

app:
  jwt:
    # Must match auth-service app.jwt.secret; override in both services with the same value.
    secret: ${APP_JWT_SECRET}

spring:
  application:
    name: api-gateway
  lifecycle:
    timeout-per-shutdown-phase: 30s
  data:
    redis:
      host: ${REDIS_HOST:localhost}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:}
      timeout: 2s
  cloud:
    gateway:
      server:
        webflux:
          httpclient:
            connect-timeout: 3000
            response-timeout: 10s
          discovery:
            locator:
              enabled: ${GATEWAY_DISCOVERY_LOCATOR_ENABLED:false}
              lower-case-service-id: true
          globalcors:
            add-to-simple-url-handler-mapping: true
            cors-configurations:
              "[/**]":
                allowedOrigins: ${CORS_ALLOWED_ORIGINS}
                allowedMethods:
                  - GET
                  - POST
                  - PUT
                  - PATCH
                  - DELETE
                  - OPTIONS
                allowedHeaders:
                  - Authorization
                  - Content-Type
                allowCredentials: true
                maxAge: 3600
          routes:
            - id: auth-public
              uri: lb://auth-service
              predicates:
                - Path=/api/auth/login,/api/auth/register,/api/auth/refresh
              filters:
                - name: RequestRateLimiter
                  args:
                    redis-rate-limiter.replenishRate: ${RATE_LIMIT_AUTH_REPLENISH:5}
                    redis-rate-limiter.burstCapacity: ${RATE_LIMIT_AUTH_BURST:10}
                    redis-rate-limiter.requestedTokens: 1
                    key-resolver: "#{@ipKeyResolver}"
                - name: CircuitBreaker
                  args:
                    name: authServiceCircuitBreaker
                    fallbackUri: forward:/fallback/auth-service

            - id: auth-protected
              uri: lb://auth-service
              predicates:
                - Path=/api/auth/**
              filters:
                - name: RequestRateLimiter
                  args:
                    redis-rate-limiter.replenishRate: ${RATE_LIMIT_API_REPLENISH:30}
                    redis-rate-limiter.burstCapacity: ${RATE_LIMIT_API_BURST:60}
                    redis-rate-limiter.requestedTokens: 1
                    key-resolver: "#{@userKeyResolver}"
                - name: CircuitBreaker
                  args:
                    name: authServiceCircuitBreaker
                    fallbackUri: forward:/fallback/auth-service

            - id: user-service
              uri: lb://user-service
              predicates:
                - Path=/api/users/**
              filters:
                - name: RequestRateLimiter
                  args:
                    redis-rate-limiter.replenishRate: ${RATE_LIMIT_API_REPLENISH:30}
                    redis-rate-limiter.burstCapacity: ${RATE_LIMIT_API_BURST:60}
                    redis-rate-limiter.requestedTokens: 1
                    key-resolver: "#{@userKeyResolver}"
                - name: Retry
                  args:
                    retries: 2
                    methods: GET
                    statuses: BAD_GATEWAY,SERVICE_UNAVAILABLE,GATEWAY_TIMEOUT
                    exceptions: java.io.IOException,java.util.concurrent.TimeoutException
                    backoff:
                      firstBackoff: 100ms
                      maxBackoff: 500ms
                      factor: 2
                - name: CircuitBreaker
                  args:
                    name: userServiceCircuitBreaker
                    fallbackUri: forward:/fallback/user-service

resilience4j:
  circuitbreaker:
    configs:
      default:
        slidingWindowSize: 10
        minimumNumberOfCalls: 5
        permittedNumberOfCallsInHalfOpenState: 3
        waitDurationInOpenState: 10s
        failureRateThreshold: 50
  timelimiter:
    configs:
      default:
        timeoutDuration: 8s
        cancelRunningFuture: true

eureka:
  instance:
    prefer-ip-address: true
  client:
    fetch-registry: true
    register-with-eureka: true
    service-url:
      defaultZone: http://${EUREKA_USER}:${EUREKA_PASSWORD}@${EUREKA_HOST}:8761/eureka/

management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-details: never
      probes:
        enabled: true
      group:
        readiness:
          include: readinessState,redis
  tracing:
    sampling:
      probability: 1.0

logging:
  pattern:
    console: "%d{yyyy-MM-dd HH:mm:ss.SSS} %5p [${spring.application.name:-},%X{traceId:-},%X{spanId:-}] %-40.40logger{39} : %m%n"
```

- [ ] **Step 2: Commit `application.yml`**

```powershell
git add backend/api-gateway/src/main/resources/application.yml
git commit -m "feat(gateway): configure rate limiting, circuit breaker, timeouts and graceful shutdown"
```

---

### Task 6: Viết `ApiGatewayContextTest` & Kiểm chứng Toàn diện Phase 1

**Files:**
- Create: `backend/api-gateway/src/test/java/com/agriculture/gateway/ApiGatewayContextTest.java`

- [ ] **Step 1: Viết `ApiGatewayContextTest.java` kiểm tra binding `application.yml`, Routes và KeyResolver beans**

```java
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
                "management.health.redis.enabled=false"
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
```

- [ ] **Step 2: Chạy toàn bộ test suite `api-gateway` và toàn backend reactor**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -am -DskipTests=false verify
```
Expected: `BUILD SUCCESS`, toàn bộ `JwtAuthenticationGlobalFilterTest` (7), `RateLimiterConfigTest` (5), `GatewayFallbackControllerTest` (2), `ApiGatewayContextTest` (1) đều pass.

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -DskipTests=false verify
```
Expected: `BUILD SUCCESS` cho toàn bộ 14 modules.

- [ ] **Step 3: Build Docker image `api-gateway` để kiểm chứng đóng gói Phase 1**

Run (PowerShell):
```powershell
docker build -f backend/api-gateway/Dockerfile -t local/api-gateway:phase1-test backend
```
Expected: Build thành công không lỗi.

- [ ] **Step 4: Commit `ApiGatewayContextTest`**

```powershell
git add backend/api-gateway/src/test/java/com/agriculture/gateway/ApiGatewayContextTest.java
git commit -m "test(gateway): add Spring context test verifying route locator and YAML binding"
```

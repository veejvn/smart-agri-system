# Design Specification: Phase 1 — Edge & Infra Base (Redis + API Gateway)

**Ngày lập:** 2026-12-06  
**Dự án:** Smart Agriculture Management System  
**Module:** `api-gateway`, `docker-compose.yml`, `deploy/compose/compose.prod.yml`, `.github/workflows/ci.yml`  
**Kiến trúc tổng thể:** [Backend Production Architecture](../../architecture/backend-production-architecture.md) (Mục 4.9, 4.10 & Mục 5 `Phase 1`)  
**Tài liệu bảo mật liên quan:** [Security Architecture](../../security/SECURITY_ARCHITECTURE.md)

---

## 1. Mục tiêu & Phạm vi (Goal & Scope)

### Mục tiêu

Hoàn thiện lớp bảo vệ và điều phối ngoài rìa (**Edge & Infra Base**) trước khi xây dựng thư viện dùng chung (`platform-common`) hay mở thêm route cho các microservice nghiệp vụ mới. Cụ thể gồm: đưa **Redis 7** vào hạ tầng chính và nâng cấp **`api-gateway`** với **Rate Limiting**, **HTTP Timeouts**, **Circuit Breaker (Fallback `ProblemDetail` 503)**, **Retry an toàn cho `GET`**, **tắt discovery auto-route mặc định**, **Graceful Shutdown** và **Readiness probe kiểm tra Redis**.

### Trong phạm vi (In-Scope)

- Bổ sung dịch vụ `redis` (`redis:7-alpine`, xác thực password, giới hạn bộ nhớ `allkeys-lru`, chỉ chạy trong mạng nội bộ) vào `docker-compose.yml` và `deploy/compose/compose.prod.yml`; cập nhật `.env.example`, `deploy/compose/.env.example`, và job `compose-config` trong `.github/workflows/ci.yml`.
- Nâng cấp `backend/api-gateway/pom.xml` thêm `spring-boot-starter-data-redis-reactive` và `spring-cloud-starter-circuitbreaker-reactor-resilience4j` (kèm `spring-boot-starter-webflux-test` hoặc test support cho `WebTestClient`).
- Cài đặt **Rate Limiting** phân tầng bằng `RedisRateLimiter` (`ipKeyResolver` cho Auth public, `userKeyResolver` `@Primary` cho các API đã xác thực).
- Cài đặt **Circuit Breaker + Fallback Controller** (`GatewayFallbackController` tại `/fallback/{service}` trả về HTTP `503 Service Unavailable` theo chuẩn RFC 7807 `ProblemDetail`).
- Cấu hình `httpclient` connect/response timeouts, `Retry` chỉ dành cho `GET` trên route `user-service`, tắt `discovery.locator.enabled` theo mặc định (`${GATEWAY_DISCOVERY_LOCATOR_ENABLED:false}`), bật `server.shutdown: graceful`, và mở rộng readiness probe gồm `readinessState,redis`.
- Bổ sung unit test & context test cho `RateLimiterConfig`, `GatewayFallbackController`, và cấu hình route/YAML của `api-gateway`.

### Ngoài phạm vi (Out-of-Scope)

- Chưa triển khai logic cho `platform-common` (`GlobalExceptionHandler`, `GatewayIdentityFilter`, `BaseEntity`, `@Idempotent`, Kafka DLT — thuộc **Phase 2**).
- Chưa mở route mới cho `/api/crops/**`, `/api/weather/**`, `/api/forum/**`, `/api/notifications/**` (sẽ mở từng phần ở **Phase 3 & Phase 5** khi service đạt Definition of Done).
- Chưa provision Redis managed service trên `render.yaml` (chỉ ghi chú các biến môi trường `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` cần khai báo nếu triển khai lên Render).

---

## 2. Thiết kế Hạ tầng Redis (`docker-compose.yml` & `compose.prod.yml`)

### 2.1. Cấu hình Container Redis

- **Image:** `redis:7-alpine`
- **Command:**
  ```text
  redis-server --requirepass <REDIS_PASSWORD> --maxmemory 128mb --maxmemory-policy allkeys-lru
  ```
- **Cô lập mạng (Network Isolation):**
  - Trong `docker-compose.yml`: chỉ gắn `networks: [backend-net]`, **không** mở port `6379` ra host.
  - Trong `deploy/compose/compose.prod.yml`: chỉ gắn `networks: [backend]`, gắn volume `redis-data:/data` (hoặc tùy chọn RDB/AOF nhẹ; với Rate Limiter + Cache không yêu cầu persistent nặng nhưng giữ volume để hỗ trợ Cache ở Phase sau).
- **Healthcheck:**
  - Dùng `CMD-SHELL` kiểm tra `redis-cli -a "$$REDIS_PASSWORD" ping | grep -q PONG` (tránh truyền password dạng hardcode).
- **`api-gateway` dependency & env vars:**
  - `api-gateway` khai báo `depends_on: redis: condition: service_healthy`.
  - Truyền `REDIS_HOST=redis`, `REDIS_PORT=6379`, `REDIS_PASSWORD=${REDIS_PASSWORD}`.

### 2.2. Đồng bộ Biến môi trường & CI Validation

- `.env.example`: bổ sung `REDIS_PASSWORD=change_me`.
- `deploy/compose/.env.example`: bổ sung `REDIS_PASSWORD=` (kèm comment hướng dẫn tạo chuỗi ngẫu nhiên).
- `.github/workflows/ci.yml` (job `compose-config`): bổ sung `REDIS_PASSWORD=ci_only_redis_password` vào env placeholder khi chạy `docker compose ... config --quiet`.

---

## 3. Thiết kế Rate Limiting tại `api-gateway`

### 3.1. Thứ tự Thực thi Filter (Filter Ordering Guarantee)

`JwtAuthenticationGlobalFilter` implement `Ordered` trả về `Ordered.HIGHEST_PRECEDENCE`. Nhờ vậy, đối với mọi request đi vào Gateway:

1. `JwtAuthenticationGlobalFilter` chạy **trước** `RequestRateLimiter`:
   - Xóa sạch mọi header `X-User-Id`, `X-Username`, `X-Roles` giả mạo từ client.
   - Nếu là đường dẫn protected, xác thực JWT và tiêm `X-User-Id` hợp lệ từ claim.
2. `RequestRateLimiter` chạy **sau** khi danh tính đã được làm sạch/xác thực:
   - `KeyResolver` có thể tin tưởng đọc `X-User-Id` cho các route đã qua xác thực mà không sợ client giả mạo header để né hoặc tấn công rate limit của người khác.

### 3.2. Phân tầng KeyResolver (`RateLimiterConfig`)

- **`ipKeyResolver`** (`@Bean("ipKeyResolver")`):
  - Lấy địa chỉ IP đầu tiên trong header `X-Forwarded-For` (khi đứng sau Nginx/Reverse Proxy), cắt khoảng trắng; nếu không có thì fallback sang `exchange.getRequest().getRemoteAddress().getAddress().getHostAddress()`, cuối cùng fallback `"unknown"`.
  - Dùng cho route public xác thực (`auth-public`: `/api/auth/login`, `/api/auth/register`, `/api/auth/refresh`).
- **`userKeyResolver`** (`@Bean("userKeyResolver")` + `@Primary`):
  - Ưu tiên đọc `X-User-Id` từ request headers (prefix `"user:" + userId`); nếu thiếu (trường hợp fallback) thì lấy `"ip:" + resolveClientIp(exchange)`.
  - Dùng cho `auth-protected` (`/api/auth/**`, ví dụ `/api/auth/logout`) và `user-service` (`/api/users/**`).
  - Đánh dấu `@Primary` để tránh lỗi Spring `NoUniqueBeanDefinitionException` khi Spring Cloud Gateway auto-inject `KeyResolver`.

### 3.3. Ngưỡng Giới hạn & Tùy biến qua Biến môi trường

| Route ID         | Paths                                                         | KeyResolver           | `replenishRate` (req/s) | `burstCapacity` | Env Overrides                                        |
| ---------------- | ------------------------------------------------------------- | --------------------- | ----------------------- | --------------- | ---------------------------------------------------- |
| `auth-public`    | `/api/auth/login`, `/api/auth/register`, `/api/auth/refresh`  | `#{@ipKeyResolver}`   | `5`                     | `10`            | `RATE_LIMIT_AUTH_REPLENISH`, `RATE_LIMIT_AUTH_BURST` |
| `auth-protected` | `/api/auth/**` (các endpoint cần JWT, như `/api/auth/logout`) | `#{@userKeyResolver}` | `30`                    | `60`            | `RATE_LIMIT_API_REPLENISH`, `RATE_LIMIT_API_BURST`   |
| `user-service`   | `/api/users/**`                                               | `#{@userKeyResolver}` | `30`                    | `60`            | `RATE_LIMIT_API_REPLENISH`, `RATE_LIMIT_API_BURST`   |

Khi vượt ngưỡng, `RedisRateLimiter` trả về HTTP `429 Too Many Requests` kèm header `X-RateLimit-Remaining`, `X-RateLimit-Burst-Capacity`, `X-RateLimit-Replenish-Rate`.

---

## 4. Thiết kế Timeouts, Load Balancing, Circuit Breaker, Retry & Graceful Shutdown

### 4.1. HTTP Client Timeouts & Discovery Locator

- Cấu hình tại `spring.cloud.gateway.server.webflux.httpclient`:
  - `connect-timeout: 3000` (3 giây)
  - `response-timeout: 10s` (10 giây)
- **Tắt Discovery Auto-Route ở Production:**
  - `spring.cloud.gateway.server.webflux.discovery.locator.enabled: ${GATEWAY_DISCOVERY_LOCATOR_ENABLED:false}`
  - _Lý do:_ Nếu bật auto-route `/auth-service/**` hay `/user-service/**`, client có thể đi tắt qua route tự động và **né toàn bộ** `RequestRateLimiter` và `CircuitBreaker` được gắn trên các route tường minh.
  - Load balancing vẫn hoạt động đầy đủ qua URI `lb://auth-service` và `lb://user-service` (Spring Cloud LoadBalancer + Eureka).

### 4.2. Circuit Breaker & Fallback (`ProblemDetail` RFC 7807)

- Tích hợp `spring-cloud-starter-circuitbreaker-reactor-resilience4j`.
- Cấu hình Resilience4j mặc định:
  - `slidingWindowSize: 10`, `minimumNumberOfCalls: 5`, `failureRateThreshold: 50`, `waitDurationInOpenState: 10s`, `permittedNumberOfCallsInHalfOpenState: 3`.
  - `timelimiter.configs.default.timeoutDuration: 8s` (nhỏ hơn `response-timeout: 10s` của Gateway để Circuit Breaker ngắt sạch trước khi Netty timeout).
- **Fallback Controller (`GatewayFallbackController`):**
  - Expose `@RequestMapping("/fallback/{service}")` (chỉ phục vụ `forward:/fallback/...` nội bộ từ `CircuitBreaker` filter, **không** đưa `/fallback/**` vào `JwtAuthenticationGlobalFilter.isPublicPath`).
  - Trả về HTTP `503 Service Unavailable`, `Content-Type: application/problem+json`, body theo chuẩn RFC 7807 `ProblemDetail`:
    ```json
    {
      "type": "about:blank",
      "title": "Service Unavailable",
      "status": 503,
      "detail": "The auth-service is currently unavailable. Please try again later.",
      "service": "auth-service",
      "timestamp": "2026-12-06T15:00:00Z"
    }
    ```

### 4.3. Retry an toàn (Idempotent GET-only)

- Chỉ áp dụng `Retry` filter trên route `user-service` với cấu hình chặt chẽ:
  - `retries: 2`
  - `methods: GET` (tuyệt đối **không** retry `POST`, `PUT`, `PATCH`, `DELETE` khi chưa có Idempotency-Key ở Phase 2).
  - `statuses: BAD_GATEWAY, SERVICE_UNAVAILABLE, GATEWAY_TIMEOUT`
  - `exceptions: java.io.IOException, java.util.concurrent.TimeoutException`
  - `backoff: firstBackoff: 100ms, maxBackoff: 500ms, factor: 2`
- _Thứ tự filter trên route:_ `RequestRateLimiter` -> `Retry` -> `CircuitBreaker` (khi `user-service` gặp lỗi 502/503 tạm thời trên request `GET`, Retry thử sang instance khác qua `lb://user-service`; nếu vẫn lỗi liên tiếp vượt ngưỡng, Circuit Breaker mở mạch và forward sang `/fallback/user-service`).

### 4.4. Graceful Shutdown & Health Readiness Probe

- `server.shutdown: graceful` và `spring.lifecycle.timeout-per-shutdown-phase: 30s`.
- `management.endpoint.health.group.readiness.include: readinessState,redis` để Docker/K8s chỉ định tuyến traffic vào Gateway khi kết nối Redis đã sẵn sàng.

---

## 5. Kiến trúc Kiểm thử (Testing Strategy)

1. **`RateLimiterConfigTest` (Unit Test):**
   - `ipKeyResolver`: trích xuất đúng IP đầu tiên trong `X-Forwarded-For`; fallback `RemoteAddress`; fallback `"unknown"`.
   - `userKeyResolver`: ưu tiên `X-User-Id` (`"user:42"`); fallback `"ip:..."` khi thiếu `X-User-Id`.
2. **`GatewayFallbackControllerTest` (WebFlux Controller Test):**
   - Xác minh `GET`/`POST` tới `/fallback/auth-service` và `/fallback/user-service` trả về `503 Service Unavailable`, header `application/problem+json`, chứa `title`, `detail`, `service`, `timestamp`.
3. **`JwtAuthenticationGlobalFilterTest` (Regression Check):**
   - Toàn bộ 7 test case hiện có tiếp tục pass không hồi quy.
4. **`ApiGatewayContextTest` (`@SpringBootTest`):**
   - Load toàn bộ Spring Context của `api-gateway` với cấu hình `application.yml` mới (tắt Eureka registration và tắt Redis health check khi test unit không có Docker Redis) để xác nhận không có lỗi YAML binding, xung đột `KeyResolver` bean, hay sai cú pháp filter `RequestRateLimiter` / `CircuitBreaker` / `Retry`.

---

## 6. Tiêu chí Nghiệm thu (Acceptance Criteria)

1. `docker compose config --quiet` (với `docker-compose.yml` có `redis`) thoát mã `0`.
2. `deploy/compose/compose.prod.yml` pass validation với env placeholder có `REDIS_PASSWORD`.
3. `cd backend; .\mvnw.cmd -B -ntp -pl api-gateway -am -DskipTests=false verify` pass toàn bộ test (`BUILD SUCCESS`).
4. `docker build -f backend/api-gateway/Dockerfile -t local/api-gateway:phase1-test backend` đóng gói image thành công.

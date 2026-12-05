# Tài liệu Định hướng Kiến trúc: Phát triển Hệ thống Backend theo hướng Production

**Ngày lập:** 2026-12-05  
**Dự án:** Smart Agriculture Management System  
**Phạm vi:** Toàn bộ tầng Backend (`backend/` — Spring Boot `4.1.1`, Java `25`, Spring Cloud `2025.1.3`) và hạ tầng hỗ trợ (`docker-compose`, `deploy/`, CI/CD)  
**Chiến lược cốt lõi:** **Base-First, Blueprint-Driven** (Xây nền tảng chuẩn trước -> Kiểm chứng trọn vẹn trên 1 service mẫu -> Nhân bản đồng bộ sang các service còn lại).

---

## 1. Mục tiêu & Nguyên tắc tiếp cận

Mục tiêu của giai đoạn phát triển tiếp theo là chuyển dịch hệ thống từ trạng thái *"chạy được MVP / một phần đang scaffold"* sang **hệ thống Microservices đạt chuẩn Production**, đảm bảo đầy đủ **10 trụ cột kỹ thuật cốt lõi**:

1. **RESTful API** (chuẩn contract, validation, xử lý lỗi thống nhất, phân trang, OpenAPI)
2. **Authenticate & Authorize** (xác thực tại biên, phân quyền RBAC và kiểm tra quyền sở hữu ở từng service)
3. **Index DB** (quản lý schema bằng migration tool, đánh index theo truy vấn thực tế)
4. **Transaction** (ranh giới transaction rõ ràng, đảm bảo nhất quán dữ liệu và Outbox cho event)
5. **Caching** (Redis Cache-Aside, TTL hợp lý, chiến lược xóa cache và chống cache stampede)
6. **Message Queue** (Kafka tin cậy với Retry, Dead Letter Topic, schema chuẩn và chống xử lý trùng)
7. **Concurrency** (kiểm soát ghi đồng thời bằng Optimistic/Pessimistic Locking)
8. **Idempotency** (chống double-submit ở HTTP `POST` và xử lý trùng sự kiện ở Consumer)
9. **Rate Limiting** (bảo vệ hệ thống tại API Gateway bằng Redis Token Bucket)
10. **Load Balancing & Resilience** (cân bằng tải qua Eureka/Spring Cloud LoadBalancer, timeout, retry, circuit breaker)

### Nguyên tắc "Làm Base trước, nhưng không tách rời thực tế"
* **Những thành phần xuyên suốt (Cross-cutting)** như Gateway Rate Limiting, Global Exception Handler, AuthZ Context Filter, BaseEntity (`@Version`), Idempotency Aspect, Kafka Error/DLT Config **phải được xây thành nền tảng (Base) trước** để mọi service dùng chung một chuẩn.
* **Những thành phần gắn với dữ liệu nghiệp vụ** như DB Indexing, Transaction boundary, Cache invalidation **không thể viết chung trừu tượng hoàn toàn**; chúng sẽ được thiết kế quy chuẩn ở Base, sau đó lắp ráp và kiểm chứng hoàn chỉnh trên **1 service mẫu (`crop-service`)** làm Blueprint chuẩn trước khi nhân bản.

---

## 2. Đánh giá Hiện trạng & Khoảng trống (Gap Analysis)

Hệ thống hiện đang phát triển ở hai mức độ khác nhau:
* **Cụm nền tảng đã kích hoạt triển khai** (`discovery-service`, `api-gateway`, `auth-service`, `user-service`): Đã có bảo mật JWT ở Gateway, non-root Dockerfile, readiness probes, Micrometer `traceId`, CI build image, Compose/K8s/Render.
* **Cụm nghiệp vụ chưa kích hoạt** (`crop-service`, `weather-service`, `forum-service`, `notification-service`): Đang bị comment trong `docker-compose.yml` gốc, chưa có route tường minh ở `api-gateway`, Dockerfile còn chạy `root` và thiếu `curl`, cấu hình `application.yml` vẫn để `show-details: always` và fallback credential mặc định.

| # | Trụ cột Production | Hiện trạng thực tế trong mã nguồn | Khoảng trống cần giải quyết |
|---|---|---|---|
| 1 | **RESTful API** | Mới có `spring-boot-starter-validation` ở `auth-service`; chưa có global error handler chuẩn; `crop-service` ném `RuntimeException` (500); chưa chuẩn hóa phân trang. | Chuẩn hóa RFC 7807 (`ProblemDetail`), `PageResponse<T>`, `@Valid` đồng bộ, OpenAPI docs. |
| 2 | **AuthN & AuthZ** | **AuthN** tốt tại `JwtAuthenticationGlobalFilter` (HS256, xóa header giả `X-User-*`, tiêm `X-User-Id`, `X-Username`, `X-Roles`). **AuthZ** ở downstream yếu: `crop-service` (`/plots/{plotId}/crops`, `/{cropId}/logs`) và `notification-service` (`/{id}/read`) bị lỗ hổng **IDOR**. | Base Security Filter đọc `X-User-*` vào `SecurityContextHolder` để dùng `@PreAuthorize`; bắt buộc Ownership check trong Service layer. |
| 3 | **Index DB** | Chưa có `@Index` trên JPA Entity hay Mongo Document; tất cả SQL service dùng `hibernate.ddl-auto: update`; chưa có Flyway/Liquibase. | Chuyển sang **Flyway** (`ddl-auto: validate`), đánh index trên các khóa ngoại/cột lọc thường xuyên; cấu hình Mongo index tự động có kiểm soát. |
| 4 | **Transaction** | Mới có `@Transactional` ở 3 chỗ trong `auth-service`. Chưa quy định rõ `readOnly = true` cho query, chưa có Outbox Pattern cho luồng DB + Kafka. | Chuẩn hóa `@Transactional` boundary ở tầng Service; thiết kế bảng `outbox_events` cho luồng phát sự kiện tin cậy. |
| 5 | **Caching** | `redis` mới có trong `docker/docker-compose.yml` (chưa có trong `docker-compose.yml` gốc/prod); chưa service nào dùng `spring-boot-starter-data-redis`; chỉ có `@EnableCaching` trong `forum-service`. | Đưa Redis vào cụm hạ tầng chính; tích hợp `RedisCacheManager` với TTL theo domain và eviction rõ ràng. |
| 6 | **Message Queue** | `weather-service` (Producer) và `notification-service` (Consumer) đã nối Kafka cơ bản, nhưng `trusted.packages: "*"` kém an toàn, thiếu Retry & Dead Letter Topic (DLT). | Siết trusted packages, chuẩn hóa `DomainEvent<T>`, cấu hình `DefaultErrorHandler` + Backoff + `.DLT`. |
| 7 | **Concurrency** | Chưa có `@Version` (Optimistic Locking) hoặc `@Lock` ở bất kỳ entity nào -> dễ mất dữ liệu khi cập nhật đồng thời (lost update). | Thêm `version` (`@Version`) vào `BaseEntity`; ánh xạ `OptimisticLockingFailureException` thành HTTP `409 Conflict`. |
| 8 | **Idempotency** | Chưa có cơ chế `Idempotency-Key` cho HTTP `POST` và chưa có chống trùng sự kiện cho Kafka Consumer. | Xây dựng `@Idempotent` (AOP + Redis `SET NX EX`) cho REST `POST` và lưu `eventId` đã xử lý ở Consumer. |
| 9 | **Rate Limiting** | `api-gateway` chưa có bất kỳ bộ giới hạn tốc độ nào -> dễ bị brute-force `/api/auth/login` hoặc quá tải API. | Bật `RequestRateLimiter` dùng Redis Token Bucket tại `api-gateway`, tách chính sách IP vs User. |
| 10 | **Load Balancing** | Có client-side LB cơ bản qua Eureka (`lb://service-name`), nhưng chưa cấu hình timeouts, circuit breaker tại Gateway và multi-replica. | Cấu hình HTTP client timeouts, retry an toàn cho `GET`, Circuit Breaker tại Gateway, chuẩn hóa `HealthCheck` & multi-instance. |

---

## 3. Quyết định Kiến trúc Cốt lõi (Architecture Decisions)

### AD-01: Tổ chức `backend/` theo mô hình Multi-Module Maven + Tác động Build/Deploy
* **Hiện trạng:** 8 thư mục con trong `backend/` hiện là 8 dự án Maven độc lập hoàn toàn (không có `backend/pom.xml`). Toàn bộ `Dockerfile`, `.github/workflows/ci.yml`, `docker-compose.yml` và `render.yaml` đang đặt Docker build context tại `./backend/<service>`.
* **Quyết định:** Chuyển `backend/` sang **Maven Multi-Module** với `backend/pom.xml` làm Parent/Aggregator POM, bổ sung các module thư viện dùng chung:
  ```text
  backend/
  ├── pom.xml                       # Parent POM (quản lý versions, plugins, BOM)
  ├── platform-common/              # Shared base libraries (không phải app chạy độc lập)
  │   ├── common-core/              # DomainEvent, PageResponse, Exceptions, Constants
  │   ├── common-web/               # ProblemDetail Handler, AuthZ Context Filter, Idempotency AOP
  │   ├── common-data-jpa/          # BaseEntity (@Version, audit), JPA helper
  │   └── common-messaging/         # Kafka Producer/Consumer base config, Backoff + DLT
  ├── discovery-service/
  ├── api-gateway/
  ├── auth-service/
  ├── user-service/
  ├── crop-service/
  ├── weather-service/
  ├── forum-service/
  └── notification-service/
  ```
* **Tác động hạ tầng cần cập nhật đồng thời ở Phase 0:**
  * Đổi Docker build context của các service phụ thuộc `platform-common` từ `./backend/<service>` lên `./backend` (Dockerfile copy `pom.xml`, `platform-common/`, `<service>/` và chạy `mvn -pl <service> -am package -DskipTests`).
  * Cập nhật `context` tương ứng trong `docker-compose.yml`, `.github/workflows/ci.yml` và `render.yaml` để **không làm gãy pipeline CI/CD hiện tại**.
  * Lưu ý tương thích Spring Boot 4.1 / WebFlux vs Servlet: `api-gateway` chạy trên **WebFlux (Reactive)** nên chỉ phụ thuộc `common-core`, tuyệt đối không kéo Servlet/JPA từ `common-web`/`common-data-jpa` vào Gateway.

### AD-02: Trust Model A mở rộng — Edge AuthN + Downstream RBAC & Ownership
* Giữ nguyên mô hình tin cậy **Trust Model A**:
  1. `api-gateway` là điểm kiểm tra JWT duy nhất ở biên (`JwtAuthenticationGlobalFilter`), lọc bỏ header giả mạo `X-User-*`, giải mã token và tiêm `X-User-Id`, `X-Username`, `X-Roles`.
  2. Mạng nội bộ (`backend-net` với `internal: true` trong Compose / ClusterIP trong K8s) cô lập hoàn toàn các microservice khỏi truy cập trực tiếp từ Internet.
  3. **Bổ sung cho Production:** Tại các service nội bộ (dùng `common-web`), một `OncePerRequestFilter` đọc `X-User-Id`, `X-Username`, `X-Roles` để khởi tạo `SecurityContextHolder` với `GrantedAuthority`. Từ đó:
     * Dùng `@PreAuthorize("hasRole('ADMIN')")` cho phân quyền vai trò (RBAC).
     * Dùng `@CurrentUser AuthenticatedUser` để lấy danh tính sạch và kiểm tra **Ownership** (`resource.getUserId().equals(currentUser.id())`) trong Service layer.

### AD-03: Quản lý Schema Production & Hạ tầng Redis
* **PostgreSQL:** Cấm dùng `hibernate.ddl-auto: update` ở production. Toàn bộ service dùng PostgreSQL chuyển sang **Flyway** (`classpath:db/migration/V1__...sql`) kết hợp `hibernate.ddl-auto: validate`.
* **Redis:** Đưa `redis:7-alpine` (có password & memory policy `allkeys-lru` / `volatile-lru` tùy nhu cầu, hoặc tách DB/prefix rõ ràng) thành thành phần bắt buộc trong `docker-compose.yml` và `deploy/compose/compose.prod.yml` để phục vụ đồng thời **Rate Limiting**, **Caching** và **Idempotency**.

---

## 4. Đặc tả Kỹ thuật cho 10 Trụ cột Production

### 4.1. RESTful API
* **Chuẩn hóa phản hồi lỗi (RFC 7807):** Sử dụng `ProblemDetail` của Spring (`application/problem+json`) qua `GlobalExceptionHandler` trong `common-web`, luôn gắn kèm `traceId`, `timestamp`, `errorCode` và danh sách `fieldErrors` khi lỗi validation (`400 Bad Request`).
* **Chuẩn hóa phản hồi thành công & tương thích Frontend:**
  * Các endpoint hiện hữu đã nối Frontend (`/api/auth/**`, `/api/users/**`) giữ nguyên payload contract hiện tại để tránh phá vỡ `auth-mapper.ts` và `useUserHooks.ts`.
  * Danh sách có phân trang chuẩn hóa qua `PageResponse<T>` (`items`, `page`, `size`, `totalElements`, `totalPages`, `hasNext`), giới hạn cứng `max-page-size = 100`.
* **Tài liệu hóa API:** Tích hợp `springdoc-openapi` (chỉ bật UI ở profile `dev`/`staging`, tắt ở `prod` nếu không qua auth nội bộ).

### 4.2. Authenticate & Authorize
* **Authentication (`auth-service` + `api-gateway`):**
  * Access Token ngắn hạn + Refresh Token lưu DB kèm rotation/revocation khi logout.
  * Gateway whitelist chính xác từng endpoint public (`/api/auth/login`, `/api/auth/register`, `/api/auth/refresh`, `/error`, `/actuator/health/**`).
* **Authorization (Downstream Services via `common-web`):**
  * `@EnableMethodSecurity` bật mặc định ở các service Servlet.
  * Quy tắc kiểm tra quyền sở hữu bắt buộc: mọi thao tác đọc/sửa/xóa tài nguyên riêng tư (`FarmPlot`, `Crop`, `CropLog`, `Notification`, `Post`, `Comment`) phải xác minh `ownerId == currentUser.id()` hoặc vai trò `ROLE_ADMIN`, nếu vi phạm trả về `403 Forbidden` (hoặc `404` tùy chính sách chống dò ID).

### 4.3. Index DB
* **Nguyên tắc:** Không đánh index bừa bãi lên mọi cột; mọi index phải tương ứng với một truy vấn thực tế (FK, bộ lọc `WHERE`, sắp xếp `ORDER BY`).
* **Danh mục Index nền tảng cho các bảng hiện có:**
  * `auth_db`: `users(username)`, `users(email)`, `refresh_tokens(token)` (unique), `refresh_tokens(user_id)`.
  * `user_db`: `user_profiles(user_id)` (unique), `farm_locations(user_id)`.
  * `crop_db`: `farm_plots(user_id)`, `crops(plot_id, status)`, `crop_logs(crop_id, log_date DESC)`.
  * `notification_db`: `notifications(user_id, is_read, created_at DESC)`.
  * `forum_db` (MongoDB): compound index `{ createdAt: -1 }`, `{ authorId: 1, createdAt: -1 }`, `{ postId: 1, createdAt: 1 }` trên `comments`.
* Mọi thay đổi index PostgreSQL đều phải đi qua **Flyway migration** kèm kiểm tra `EXPLAIN ANALYZE` ở giai đoạn test dữ liệu lớn.

### 4.4. Transaction & Tính toàn vẹn dữ liệu
* **Local Transaction:** Đặt `@Transactional` ở Service layer (không đặt ở Controller); các hàm chỉ đọc dùng `@Transactional(readOnly = true)` để tối ưu dirty-checking và connection pool.
* **Distributed Consistency (Transactional Outbox Pattern):**
  * Áp dụng cho các luồng vừa ghi DB vừa phát sự kiện Kafka (ví dụ: `crop-service` ghi `CropLog` -> phát event thông báo; `weather-service` phát hiện thời tiết cực đoan -> lưu lịch sử và phát `weather-alert`).
  * Luồng ghi nghiệp vụ + ghi bảng `outbox_events` nằm trong **cùng 1 local transaction**; một scheduler/relay đọc bản ghi `PENDING` đẩy lên Kafka và đánh dấu `SENT` (kết hợp Idempotent Consumer ở đầu nhận để đạt *at-least-once delivery* an toàn).

### 4.5. Caching (Redis)
* **Chiến lược chính:** **Cache-Aside** qua Spring Cache (`@Cacheable`, `@CacheEvict`, `@CachePut`) kết hợp `RedisCacheManager` cấu hình TTL riêng theo từng cache name:
  * `user-profile-view`: TTL `10 phút`, evict ngay khi `PUT /api/users/profile`.
  * `weather-current` / `weather-forecast`: TTL `15–30 phút` theo `location` (giảm gọi OpenWeatherMap API và chống vượt quota).
  * `forum-posts-page` / `crop-summary`: TTL ngắn `1–5 phút` hoặc evict khi có ghi mới.
* **An toàn Cache:**
  * Tắt `cache-null-values` hoặc đặt TTL cực ngắn (`30s`) cho negative cache để tránh cache penetration.
  * Sử dụng `sync = true` trên `@Cacheable` với các key nóng (như `weather-current`) để chống Cache Stampede (nhiều request đồng thời gọi API ngoài khi cache hết hạn).
  * Áp dụng quy tắc **Fallback gracefully**: nếu Redis tạm gián đoạn khi đọc cache, log warning và rơi về DB/API thay vì làm sập toàn bộ request (trừ Rate Limiter ở biên tùy chính sách fail-open/fail-closed).

### 4.6. Message Queue (Kafka)
* **Chuẩn Envelope (`DomainEvent<T>` trong `common-messaging`):**
  ```json
  {
    "eventId": "uuid-v4",
    "eventType": "WEATHER_ALERT_TRIGGERED",
    "schemaVersion": 1,
    "occurredAt": "2026-12-05T14:30:00Z",
    "traceId": "micrometer-trace-id",
    "payload": {}
  }
  ```
* **Độ tin cậy Producer:** Bật `acks=all`, `enable.idempotence=true`, `retries` hợp lý.
* **Độ tin cậy Consumer:**
  * Thay `spring.json.trusted.packages: "*"` bằng danh sách package cụ thể (`com.agriculture.common.messaging,com.agriculture.*`).
  * Tắt auto-commit bừa bãi; cấu hình `DefaultErrorHandler` với `ExponentialBackOff` (ví dụ 3 lần thử: 1s, 4s, 16s) và `DeadLetterPublishingRecoverer` đẩy các bản tin lỗi vĩnh viễn sang `<topic>.DLT` để điều tra hoặc replay sau.

### 4.7. Concurrency (Xử lý đồng thời)
* **Optimistic Locking (Mặc định cho toàn hệ thống):**
  * Thêm trường `@Version private Long version;` vào `BaseEntity` (trong `common-data-jpa`) cho toàn bộ JPA entity (`FarmPlot`, `Crop`, `UserProfile`, `FarmLocation`, `Notification`, ...).
  * Khi 2 request sửa cùng một bản ghi đồng thời, JPA ném `ObjectOptimisticLockingFailureException` -> `GlobalExceptionHandler` bắt và trả về HTTP `409 Conflict` với thông điệp rõ ràng.
* **Atomic Update & Pessimistic Locking:**
  * Với các trường hợp tranh chấp cao (ví dụ đếm vote/like trong forum, cập nhật số dư/quota, hoặc claim outbox row), dùng atomic query (`UPDATE ... SET count = count + 1`, MongoDB `$inc`) hoặc `SELECT ... FOR UPDATE` (`@Lock(LockModeType.PESSIMISTIC_WRITE)` / `SKIP LOCKED`).

### 4.8. Idempotency
* **HTTP API (`POST` tạo mới / kích hoạt hành động):**
  * Client gửi header `Idempotency-Key: <UUID>`.
  * Annotation `@Idempotent(ttlSeconds = 86400)` trong `common-web` sử dụng Redis key `idem:{service}:{userId}:{method}:{path}:{key}`:
    * Nếu key chưa tồn tại: lưu trạng thái `IN_PROGRESS` (`SET NX EX`), thực thi nghiệp vụ, lưu lại HTTP status + response body (chỉ cho 2xx/4xx xác định) với TTL 24h.
    * Nếu key đang `IN_PROGRESS`: trả về `409 Conflict` (yêu cầu trước đang xử lý).
    * Nếu key đã `COMPLETED` và payload hash khớp: trả về **đúng response cũ** mà không tạo dữ liệu trùng. Nếu payload hash khác: trả về `422 Unprocessable Entity` / `409 Conflict`.
* **Kafka Consumer (Idempotent Consumer):**
  * Lưu `eventId` đã xử lý thành công vào bảng `processed_events(event_id PRIMARY KEY, processed_at)` trong cùng transaction với nghiệp vụ (ví dụ `notification_db`). Nếu nhận lại `eventId` trùng, bỏ qua an toàn (`ack` ngay).

### 4.9. Rate Limiting (`api-gateway`)
* Triển khai ngay tại `api-gateway` bằng `spring-boot-starter-data-redis-reactive` + `RequestRateLimiter` (`RedisRateLimiter`):
  * **Public Auth Endpoints (`/api/auth/login`, `/api/auth/register`, `/api/auth/refresh`):** KeyResolver theo **Client IP** (hỗ trợ `X-Forwarded-For` tin cậy sau reverse proxy). Ngưỡng chặt (ví dụ: `replenishRate=5`, `burstCapacity=10`) để chống brute-force.
  * **Authenticated Business Endpoints (`/api/users/**`, `/api/crops/**`, ...):** KeyResolver theo **`X-User-Id`** (nếu chưa có thì fallback IP). Ngưỡng rộng hơn theo mức sử dụng bình thường (ví dụ: `replenishRate=30`, `burstCapacity=60`).
* Trả về HTTP `429 Too Many Requests` kèm các header `X-RateLimit-Remaining`, `Retry-After`.

### 4.10. Load Balancing & Resilience
* **Load Balancing:**
  * Internal service-to-service & Gateway routing qua **Eureka + Spring Cloud LoadBalancer** (`lb://service-name`), cấu hình health-check cache để loại sớm instance không khỏe (`eureka.client.registry-fetch-interval-seconds` tối ưu cho prod).
  * Ở tầng triển khai (`deploy/compose` / K8s / VPS Nginx): hỗ trợ chạy nhiều replica của stateless services (`user-service`, `crop-service`, `api-gateway`) với health probe `/actuator/health/readiness` và `show-details: never` ở production.
* **Resilience tại Gateway & Feign:**
  * Đặt giới hạn timeout toàn cục ở Gateway (`spring.cloud.gateway.server.webflux.httpclient.connect-timeout`, `response-timeout`), tránh treo thread/connection khi 1 service chậm.
  * Kết hợp Resilience4j Circuit Breaker + Retry (chỉ retry cho `GET`/idempotent requests với lỗi mạng tạm thời, **không retry `POST` không idempotent**).
  * Graceful shutdown (`server.shutdown: graceful`, `spring.lifecycle.timeout-per-shutdown-phase: 30s`) cho tất cả microservices.

---

## 5. Lộ trình Triển khai theo Giai đoạn (Phased Roadmap)

```text
Phase 0: Maven Multi-Module + CI/Docker Context
   │
   ▼
Phase 1: Edge & Infra Base (Redis + Gateway Rate Limit, Routes, Timeouts, CB)
   │
   ▼
Phase 2: Service Base Libraries (platform-common: Web, AuthZ, JPA/@Version, Idempotency, Kafka/DLT)
   │
   ▼
Phase 3: Blueprint Service — crop-service (Đủ 10 trụ cột + Flyway + Index + Vá IDOR + Testcontainers)
   │
   ▼
Phase 4: Nâng cấp cụm đang chạy (auth-service, user-service) lên Platform Common + Flyway
   │
   ▼
Phase 5: Nhân bản cụm nghiệp vụ còn lại
         ├── 5A: weather-service + notification-service (Kafka DLT, Redis Cache, Outbox, vá IDOR)
         └── 5B: forum-service (Sửa SEC-06 dùng batch API, phân trang, test coverage)
```

### Chi tiết các Phase

#### Phase 0 — Chuẩn hóa cấu trúc Multi-Module & Build Pipeline
* **Mục tiêu:** Thiết lập `backend/pom.xml` và bộ khung `backend/platform-common/*` mà vẫn đảm bảo CI, Docker build và Compose hoạt động xanh 100%.
* **Việc cần làm:**
  1. Tạo `backend/pom.xml` quản lý dependency versions (Spring Boot 4.1.1, Spring Cloud 2025.1.3, Lombok, Testcontainers, Springdoc, Flyway).
  2. Tạo skeleton `platform-common` (`common-core`, `common-web`, `common-data-jpa`, `common-messaging`).
  3. Cập nhật `Dockerfile` các service active và `.github/workflows/ci.yml` để build đúng với context `./backend` (cache Maven layer tốt).
* **Đầu ra nghiệm thu:** `mvn verify` ở thư mục `backend/` và workflow CI build container chạy thành công.

#### Phase 1 — Edge & Infra Base (Redis + `api-gateway`)
* **Mục tiêu:** Hoàn thiện lớp bảo vệ và điều phối ngoài rìa trước khi mở thêm bất kỳ API nghiệp vụ nào.
* **Việc cần làm:**
  1. Bổ sung `redis` (healthcheck + password env) vào `docker-compose.yml` và `deploy/compose/compose.prod.yml`.
  2. Tích hợp `spring-boot-starter-data-redis-reactive` và cấu hình **Rate Limiting** (IP cho Auth, `X-User-Id` cho API) trên `api-gateway`.
  3. Cấu hình HTTP client timeouts, Circuit Breaker fallback (`503 Service Unavailable` dạng `ProblemDetail`), graceful shutdown và khai báo route tường minh (`/api/auth/**`, `/api/users/**`, `/api/crops/**`, ...), kiểm soát chặt `discovery.locator` ở production.
* **Đầu ra nghiệm thu:** Unit/WebTestClient test cho Rate Limiter (`429`), Timeout/Circuit Breaker (`503`), và các test JWT filter hiện có tiếp tục pass.

#### Phase 2 — Phát triển `platform-common` (Service Base)
* **Mục tiêu:** Đóng gói các thành phần tái sử dụng cho 7 downstream services.
* **Việc cần làm:**
  1. **`common-core`:** `PageResponse<T>`, `DomainEvent<T>`, base exceptions (`ResourceNotFoundException`, `ForbiddenException`, `ConflictException`, `BusinessValidationException`).
  2. **`common-web`:** `GlobalExceptionHandler` (`ProblemDetail` + `traceId`), `GatewayIdentityFilter` + `@CurrentUser` + Spring Security config mặc định cho downstream (`@EnableMethodSecurity`), `@Idempotent` AOP + Redis store.
  3. **`common-data-jpa`:** `BaseEntity` (`id`, `createdAt`, `updatedAt`, `@Version`), cấu hình JPA auditing.
  4. **`common-messaging`:** Kafka Producer/Consumer factory base, `DefaultErrorHandler` + Exponential Backoff + `.DLT`, cấu trúc `OutboxEvent` entity & relay interface.
* **Đầu ra nghiệm thu:** Unit test đầy đủ cho từng thành phần trong `platform-common` (GlobalExceptionHandler, GatewayIdentityFilter, Idempotency AOP với Redis, Kafka DLT handler).

#### Phase 3 — Service Mẫu (Blueprint): `crop-service`
* **Mục tiêu:** Biến `crop-service` thành **chuẩn tham chiếu (Reference Implementation)** hội tụ đầy đủ cả 10 trụ cột, đồng thời đưa vào vận hành thực tế.
* **Việc cần làm:**
  1. Nối `crop-service` vào `platform-common`, chuyển `ddl-auto` sang `validate` + tạo **Flyway migration** (`V1__init_crop_schema.sql`, tạo bảng `farm_plots`, `crops`, `crop_logs`, `outbox_events` và toàn bộ **DB Indexes**).
  2. Vá triệt để **IDOR**: kiểm tra quyền sở hữu `plot.getUserId().equals(currentUser.id())` trên mọi endpoint `FarmPlotController` và `CropController`.
  3. Hoàn thiện **RESTful CRUD**: phân trang `GET`, `PUT`/`PATCH` (có `@Version` chống ghi đè), `DELETE` có kiểm tra quyền, `@Valid` trên toàn bộ DTO.
  4. Gắn `@Idempotent` cho `POST /api/crops/plots`, `POST /api/crops/plots/{plotId}/crops`, `POST /api/crops/{cropId}/logs`.
  5. Tích hợp Redis caching cho danh sách thửa ruộng/tóm tắt cây trồng theo user + evict khi thay đổi.
  6. Ghi `CropActivityEvent` qua **Transactional Outbox** khi tạo `CropLog`.
  7. Chuẩn hóa `application.yml` (bỏ fallback mật khẩu cứng, `show-sql: false`, `show-details: never`, `graceful shutdown`), cập nhật `Dockerfile` (non-root `spring:spring` + `curl`), bật `postgres-crop` & `crop-service` trong Compose & CI.
  8. Viết Integration Tests với **Testcontainers** (PostgreSQL + Redis + Kafka) kiểm chứng: AuthZ/IDOR (403), Optimistic Lock (409), Idempotency (replay không tạo trùng), Index/Migration (Flyway).

#### Phase 4 — Nâng cấp Đồng bộ `auth-service` & `user-service`
* **Mục tiêu:** Đưa 2 service đang chạy production về cùng mặt bằng chất lượng với Blueprint `crop-service`.
* **Việc cần làm:**
  1. Gắn `platform-common` (`ProblemDetail`, `BaseEntity`/`@Version`, `GatewayIdentityFilter` cho `user-service`).
  2. Bổ sung **Flyway** (`V1__baseline_...`) cho `auth_db` và `user_db`, chuyển `ddl-auto: validate`, tắt `show-sql: true` ở `user-service`.
  3. Tích hợp Redis Cache cho `UserProfileViewDTO` (`GET /api/users/profile/{userId}` và batch) phục vụ `forum-service` sau này.

#### Phase 5 — Nhân bản sang `weather-service`, `notification-service`, `forum-service`
* **Phase 5A — Cặp Event-Driven (`weather-service` + `notification-service`):**
  * **`weather-service`:** Lấy API key từ biến môi trường (tắt mock khi chạy prod hoặc tách adapter), bật Redis Cache (`sync = true`) + Resilience4j Circuit Breaker cho OpenWeatherMap API, dùng Outbox/Kafka chuẩn `common-messaging`, thêm Mongo index và bộ test.
  * **`notification-service`:** Áp dụng `common-web` & `common-messaging`, vá IDOR ở `PUT /api/notifications/{id}/read`, bổ sung Flyway + composite index `(user_id, is_read, created_at DESC)`, thêm `processed_events` (Idempotent Consumer), bật `.DLT` cho `weather-alert` và `crop-activity`.
* **Phase 5B — `forum-service`:**
  * Giữ vững và kiểm thử đầy đủ cơ chế đã thiết lập cho **SEC-06** ([SECURITY_ARCHITECTURE.md](../security/SECURITY_ARCHITECTURE.md)): gọi `POST /api/users/profile/batch` thay cho N+1 REST calls và không forward header `X-User-*` của người xem khi lấy profile công khai của tác giả khác.
  * Bổ sung phân trang, kiểm tra quyền tác giả khi sửa/xóa bài, `@Idempotent` khi đăng bài/bình luận, Redis cache cho danh sách bài nổi bật và viết bộ test integration.

---

## 6. Tiêu chí Nghiệm thu một Service đạt chuẩn Production (Definition of Done)

Một backend service chỉ được phép mở route công khai trên `api-gateway` và đưa vào `compose.prod.yml` khi đạt đủ checklist sau:

- [ ] **RESTful & Validation:** Mọi input DTO có `@Valid`; lỗi trả về chuẩn RFC 7807 `ProblemDetail` kèm `traceId`; danh sách có `PageResponse` giới hạn max size.
- [ ] **AuthZ & Isolation:** Đọc danh tính qua `common-web` (`SecurityContext` / `@CurrentUser`); mọi API thao tác dữ liệu riêng tư đều có test chứng minh không bị IDOR (`403`/`404`).
- [ ] **Database & Index:** Không dùng `ddl-auto: update`; schema và index quản lý 100% bằng Flyway (hoặc index initializer có kiểm soát với MongoDB).
- [ ] **Transaction & Concurrency:** Có `@Transactional` đúng ranh giới; entity có `@Version` (kiểm thử trả `409 Conflict` khi xung đột); có Outbox nếu vừa ghi DB vừa phát event.
- [ ] **Caching & Idempotency:** Có TTL + eviction rõ ràng nếu dùng Redis cache; các API `POST` nhạy cảm có `@Idempotent` hoặc Consumer có dedup `eventId`.
- [ ] **Gateway Protection:** Route được khai báo tường minh trên `api-gateway`, gắn Rate Limit, Timeout và Circuit Breaker.
- [ ] **Ops & Security Hygiene:** Không hardcode fallback secret trong `application.yml`, tắt `show-sql`, `health.show-details: never`, `graceful shutdown`, Dockerfile chạy non-root user + healthcheck probe, có log `traceId` và bộ Integration Test chạy xanh trên CI.

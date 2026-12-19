# Design Specification: Phase 2 — Service Base Libraries (`platform-common`)

**Ngày lập:** 2026-12-06  
**Dự án:** Smart Agriculture Management System  
**Module:** `backend/platform-common/` (`common-core`, `common-web`, `common-data-jpa`, `common-messaging`)  
**Kiến trúc tổng thể:** [Backend Production Architecture](../../architecture/backend-production-architecture.md) (Mục 4 & Mục 5 `Phase 2`)  
**Tài liệu bảo mật liên quan:** [Security Architecture](../../security/SECURITY_ARCHITECTURE.md)

---

## 1. Mục tiêu & Phạm vi (Goal & Scope)

### Mục tiêu
Hoàn thiện toàn bộ các thành phần nền tảng dùng chung trong 4 thư viện dưới `backend/platform-common/` (`common-core`, `common-web`, `common-data-jpa`, `common-messaging`), đi kèm bộ unit test độc lập và cơ chế Spring Boot Auto-Configuration (`META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`) để các microservice nghiệp vụ tích hợp theo mô hình plug-and-play ở Phase 3–5.

### Trong phạm vi (In-Scope)
* **`common-core`:** Hằng số định danh (`IdentityHeaders`), `AuthenticatedUser`, `PageResponse<T>` (chuẩn phân trang + giới hạn `max-page-size = 100`), `DomainEvent<T>` (envelope sự kiện Kafka chuẩn), và hệ thống ngoại lệ nghiệp vụ `DomainException` (`400`, `403`, `404`, `409`).
* **`common-web`:**
  * `GlobalExceptionHandler` (`@RestControllerAdvice`) trả lỗi chuẩn **RFC 7807 `ProblemDetail`** kèm `traceId` (MDC), `timestamp`, `errorCode`, `fieldErrors`, xử lý đồng bộ cả `OptimisticLockingFailureException` (`409`) và `AccessDeniedException` (`403`).
  * `GatewayIdentityFilter`, `@CurrentUser`, `CurrentUserArgumentResolver`, và `DownstreamSecurityAutoConfiguration` (`@ConditionalOnMissingBean(SecurityFilterChain.class)` để không xung đột với `WebSecurityConfig` của `auth-service`).
  * Cơ chế Idempotency HTTP: `@Idempotent`, `IdempotencyStore`, `IdempotencyRecord`, `RedisIdempotencyStore` (`StringRedisTemplate` tùy chọn), và `IdempotencyFilter` (`OncePerRequestFilter` + `ContentCachingRequestWrapper` / `ContentCachingResponseWrapper`).
* **`common-data-jpa`:** `BaseAuditableEntity` (`createdAt`, `updatedAt`, `@Version`), `BaseOutboxEvent` + `OutboxStatus`, và `CommonJpaAutoConfiguration` (`@EnableJpaAuditing`).
* **`common-messaging`:** `KafkaMessagingConstants` (siết `TRUSTED_PACKAGES`, hậu tố `.DLT`), `KafkaErrorHandlingProperties`, `CommonKafkaAutoConfiguration` (`DefaultErrorHandler` + `DeadLetterPublishingRecoverer` + `ExponentialBackOff`), và `IdempotentEventProcessor` + `ProcessedEventStore`.

### Ngoài phạm vi (Out-of-Scope)
* Chưa gắn `platform-common` vào các microservice nghiệp vụ (`crop-service` triển khai ở **Phase 3**, `auth-service` & `user-service` ở **Phase 4**, `weather-service` / `notification-service` / `forum-service` ở **Phase 5**).
* Chưa tạo bảng SQL hay Flyway migration trong `platform-common` (mỗi service tự sở hữu schema và migration riêng).

---

## 2. Thiết kế Chi tiết từng Module

### 2.1. `common-core` (Thuần Java 25, không kéo Web/JPA/Kafka)
> *Ràng buộc kiến trúc:* `common-core` giữ dependencies ở mức tối thiểu (chỉ Lombok `optional=true`), đảm bảo có thể dùng chung cho cả `api-gateway` (WebFlux) và 7 dịch vụ Servlet/Messaging khác.

* **`IdentityHeaders`:**
  * `USER_ID = "X-User-Id"`, `USERNAME = "X-Username"`, `ROLES = "X-Roles"`, `IDEMPOTENCY_KEY = "Idempotency-Key"`.
* **`AuthenticatedUser` (Java `record`):**
  * Trường: `Long id`, `String username`, `Set<String> roles` (luôn unmodifiable, non-null).
  * Helper: `hasRole(String role)` (tự chuẩn hóa có/không tiền tố `ROLE_`), `isAdmin()`.
* **`PageResponse<T>` (Java `record`):**
  * Hằng số: `DEFAULT_PAGE_SIZE = 20`, `MAX_PAGE_SIZE = 100`.
  * Trường: `List<T> items`, `int page`, `int size`, `long totalElements`, `int totalPages`, `boolean hasNext`.
  * Static helpers: `clampPageSize(int requestedSize)` (trả về `DEFAULT_PAGE_SIZE` nếu `<= 0`, chặn trần `MAX_PAGE_SIZE` nếu `> 100`), `of(List<T> items, int page, int size, long totalElements)`.
* **`DomainEvent<T>` (Java `record`):**
  * Trường: `String eventId`, `String eventType`, `int schemaVersion`, `Instant occurredAt`, `String traceId`, `T payload`.
  * Factory `create(String eventType, int schemaVersion, String traceId, T payload)` tự sinh `UUID.randomUUID().toString()` và `Instant.now()`.
* **Hệ thống Ngoại lệ (`DomainException`):**
  * `abstract class DomainException extends RuntimeException` chứa `int status` và `String errorCode`.
  * Các lớp con:
    * `BusinessValidationException` -> `400` (`VALIDATION_ERROR`)
    * `ForbiddenException` -> `403` (`FORBIDDEN`)
    * `ResourceNotFoundException` -> `404` (`RESOURCE_NOT_FOUND`)
    * `ConflictException` -> `409` (`CONFLICT`)

---

### 2.2. `common-web` (WebMVC, AuthZ Downstream & Idempotency)

#### A. Chuẩn hóa Xử lý Lỗi (`GlobalExceptionHandler`)
* Annotate `@RestControllerAdvice`, trả về `ResponseEntity<ProblemDetail>` với `MediaType.APPLICATION_PROBLEM_JSON`.
* Luôn gắn vào `ProblemDetail`:
  * `timestamp`: `Instant.now().toString()`
  * `traceId`: đọc từ `MDC.get("traceId")` (nếu có và không rỗng)
  * `errorCode`: mã lỗi máy đọc được (ví dụ `RESOURCE_NOT_FOUND`, `CONFLICT`, `VALIDATION_ERROR`, `ACCESS_DENIED`, `INTERNAL_ERROR`).
* Bảng ánh xạ ngoại lệ:
  1. `DomainException` -> status & `errorCode` tương ứng từ exception.
  2. `MethodArgumentNotValidException` -> `400 Bad Request`, `errorCode = "VALIDATION_ERROR"`, gắn `fieldErrors` (`Map<String, String>`).
  3. `ConstraintViolationException` / `MissingRequestHeaderException` / `HttpMessageNotReadableException` -> `400 Bad Request`.
  4. `AccessDeniedException` -> `403 Forbidden`, `errorCode = "ACCESS_DENIED"`.
  5. `OptimisticLockingFailureException` (thuộc `org.springframework.dao` / `spring-tx`, bao phủ cả JPA và MongoDB) -> `409 Conflict`, `errorCode = "CONFLICT"`.
  6. `Exception` (fallback cuối) -> `500 Internal Server Error`, log `ERROR` ở server và **ẩn chi tiết stacktrace** trong response body.

#### B. Downstream AuthZ (`GatewayIdentityFilter`, `@CurrentUser`, `DownstreamSecurityAutoConfiguration`)
* **`GatewayIdentityFilter` (`OncePerRequestFilter`):**
  * Nếu `SecurityContextHolder.getContext().getAuthentication()` đã được thiết lập (ví dụ `AuthTokenFilter` của `auth-service`), bỏ qua không ghi đè.
  * Đọc `X-User-Id`; nếu thiếu, rỗng hoặc không parse được sang `Long` -> không thiết lập authentication (để Spring Security chặn 401 trên route bảo vệ).
  * Đọc `X-Username` (fallback `""`) và `X-Roles` (chuỗi phân cách dấu `,`), chuẩn hóa từng role bảo đảm bắt đầu bằng `"ROLE_"` (ví dụ `USER` -> `ROLE_USER`, `ROLE_ADMIN` giữ nguyên).
  * Tạo `AuthenticatedUser` làm principal và đặt `UsernamePasswordAuthenticationToken` vào `SecurityContextHolder`.
* **`@CurrentUser` & `CurrentUserArgumentResolver`:**
  * Annotation đặt trên tham số controller (`@CurrentUser AuthenticatedUser user`); tự động rút từ `SecurityContextHolder.getContext().getAuthentication().getPrincipal()`. Nếu principal không phải `AuthenticatedUser`, ném `AccessDeniedException` (hoặc trả null khi `required = false`).
* **`DownstreamSecurityAutoConfiguration`:**
  * `@AutoConfiguration`, `@EnableMethodSecurity`.
  * Đăng ký `SecurityFilterChain` với `@ConditionalOnMissingBean(SecurityFilterChain.class)` (đảm bảo `auth-service` vẫn giữ nguyên `WebSecurityConfig` riêng của mình):
    * Stateless session, tắt CSRF (REST API dùng header/JWT qua Gateway), chạy `GatewayIdentityFilter` trước `UsernamePasswordAuthenticationFilter`.
    * `permitAll()` cho `/actuator/health`, `/actuator/health/**`, `/error`; toàn bộ endpoint còn lại yêu cầu `.authenticated()`.
    * `authenticationEntryPoint` (401) và `accessDeniedHandler` (403) trả về JSON chuẩn RFC 7807 `ProblemDetail`.

#### C. HTTP Idempotency (`@Idempotent`, `IdempotencyStore`, `RedisIdempotencyStore`, `IdempotencyFilter`)
* **Annotation `@Idempotent`:**
  * `@Target(ElementType.METHOD)`, `@Retention(RetentionPolicy.RUNTIME)`.
  * Thuộc tính: `long ttlSeconds() default 86400`, `boolean required() default false` (cho phép bật chế độ *chỉ áp dụng khi client gửi `Idempotency-Key`*, hoặc *bắt buộc phải gửi key* -> thiếu trả 400).
* **Interface `IdempotencyStore` & `IdempotencyRecord`:**
  * `IdempotencyStatus`: `IN_PROGRESS`, `COMPLETED`.
  * `IdempotencyRecord(IdempotencyStatus status, String requestHash, int httpStatus, String contentType, String responseBodyBase64)` (encode response bytes bằng Base64 để không phụ thuộc phiên bản Jackson hay mất dữ liệu nhị phân).
  * Methods trên `IdempotencyStore`:
    * `boolean tryAcquire(String key, String requestHash, Duration ttl)` (`SET NX EX`)
    * `Optional<IdempotencyRecord> find(String key)`
    * `void saveCompleted(String key, IdempotencyRecord record, Duration ttl)`
    * `void release(String key)`
* **`RedisIdempotencyStore`:**
  * Khai báo `spring-boot-starter-data-redis` với `<optional>true</optional>` trong `common-web/pom.xml`.
  * Kích hoạt qua `@ConditionalOnClass(StringRedisTemplate.class)` và `@ConditionalOnBean(StringRedisTemplate.class)`.
  * Lưu `IdempotencyRecord` dưới dạng chuỗi định dạng tường minh `STATUS|requestHash|httpStatus|contentType|base64Body` (tránh phụ thuộc `ObjectMapper` Jackson 2 vs Jackson 3 trên Spring Boot 4.1).
* **`IdempotencyFilter` (`OncePerRequestFilter`):**
  * Kích hoạt qua `@ConditionalOnBean(IdempotencyStore.class)`.
  * Tra cứu `HandlerMethod` từ `RequestMappingHandlerMapping`; nếu handler không có `@Idempotent`, cho đi thẳng qua chain.
  * Xây dựng key định danh: `idem:{appName}:{userOrAnon}:{METHOD}:{URI}:{idempotencyKey}`.
  * Bọc `ContentCachingRequestWrapper` và `ContentCachingResponseWrapper`, tính SHA-256 trên request body:
    * **Key chưa tồn tại (`tryAcquire == true`):** thực thi chain; nếu status `< 500` thì `saveCompleted(...)`; nếu status `>= 500` hoặc ném ngoại lệ thì `release(key)`.
    * **Key đang `IN_PROGRESS`:** trả ngay `409 Conflict` (`ProblemDetail`).
    * **Key đã `COMPLETED` và `requestHash` khớp:** replay nguyên trạng `httpStatus`, `contentType`, decode `responseBodyBase64` và gắn header `Idempotency-Replayed: true`.
    * **Key đã `COMPLETED` nhưng `requestHash` khác:** trả ngay `409 Conflict` (`ProblemDetail`, `errorCode = "IDEMPOTENCY_KEY_REUSED"`).

---

### 2.3. `common-data-jpa` (Auditing, Optimistic Locking & Outbox Base)
* **`BaseAuditableEntity` (`@MappedSuperclass`):**
  * `@EntityListeners(AuditingEntityListener.class)`
  * `@CreatedDate @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;`
  * `@LastModifiedDate @Column(name = "updated_at", nullable = false) private Instant updatedAt;`
  * `@Version @Column(name = "version", nullable = false) private Long version;`
  * *Lưu ý:* Không đặt `@Id` trong `BaseAuditableEntity` để tránh ép kiểu khóa chính lên các entity sẵn có ở `auth-service` / `user-service` / `crop-service`.
* **`OutboxStatus` & `BaseOutboxEvent` (`@MappedSuperclass`):**
  * **Quan trọng:** Dùng `@MappedSuperclass` (KHÔNG dùng `@Entity`) để service không có bảng `outbox_events` không bị lỗi `SchemaManagementException` khi bật `hibernate.ddl-auto: validate`.
  * Các trường: `eventId` (UUID), `aggregateType`, `aggregateId`, `eventType`, `topic`, `payload` (`TEXT`/`columnDefinition`), `status` (`OutboxStatus`: `PENDING`, `SENT`, `FAILED`), `retryCount`, `lastError`, `createdAt`, `publishedAt`.
  * Helper methods trên `BaseOutboxEvent`: `markSent()`, `markRetryFailed(String error, int maxRetries)`.
* **`CommonJpaAutoConfiguration`:**
  * `@AutoConfiguration`, `@EnableJpaAuditing`, đăng ký trong `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.

---

### 2.4. `common-messaging` (Kafka Reliability, `.DLT` & Idempotent Consumer)
* **`KafkaMessagingConstants`:**
  * `TRUSTED_PACKAGES = "com.agriculture.common.core,com.agriculture.common.messaging,com.agriculture.*"`
  * `DLT_SUFFIX = ".DLT"`
* **`KafkaErrorHandlingProperties` (`@ConfigurationProperties("app.kafka.error-handling")`):**
  * `initialIntervalMs = 1000L`, `multiplier = 2.0`, `maxIntervalMs = 10000L`, `maxAttempts = 3` (tổng số lần retry sau lần đầu = `maxAttempts - 1` hoặc `ExponentialBackOffWithMaxRetries`).
* **`CommonKafkaAutoConfiguration`:**
  * `@AutoConfiguration`, `@ConditionalOnClass(KafkaTemplate.class)`, `@EnableConfigurationProperties(KafkaErrorHandlingProperties.class)`.
  * Cung cấp `@Bean @ConditionalOnMissingBean(CommonErrorHandler.class)` tạo `DefaultErrorHandler` kết hợp `DeadLetterPublishingRecoverer` (đẩy sang `<topic>.DLT` giữ nguyên partition) và `ExponentialBackOffWithMaxRetries`.
  * Tự động đánh dấu các lỗi dữ liệu không thể tự phục hồi là non-retryable (`IllegalArgumentException`, `MessageConversionException`, `DeserializationException`).
* **`ProcessedEventStore` & `IdempotentEventProcessor`:**
  * `ProcessedEventStore`: `boolean tryMarkProcessed(String eventId, String consumerGroup)` (trả `true` nếu event mới và đã đánh dấu thành công, `false` nếu `eventId` đã tồn tại).
  * `IdempotentEventProcessor`: method `processOnce(String eventId, String consumerGroup, Runnable action)` — nếu `tryMarkProcessed` trả `false` thì log warning và bỏ qua an toàn, tránh xử lý trùng lặp.

---

## 3. Chiến lược Kiểm thử (Testing Strategy)

Mỗi module trong `platform-common` phải có bộ unit test độc lập chạy nhanh không cần Docker:
1. **`common-core`:** Unit test cho `AuthenticatedUser` (role normalization/check), `PageResponse` (clamp size & pagination math), `DomainEvent` (auto-UUID & timestamp), và `DomainException` status codes.
2. **`common-web`:**
   * `GlobalExceptionHandlerTest` (`MockMvcBuilders.standaloneSetup`): kiểm chứng `ProblemDetail` cho `400`, `403`, `404`, `409` (`OptimisticLockingFailureException`), `500`, và `traceId` từ MDC.
   * `GatewayIdentityFilterTest` & `CurrentUserArgumentResolverTest`: xác minh phân giải `X-User-Id`, `X-Username`, `X-Roles` vào `SecurityContextHolder`, chuẩn hóa `ROLE_`, không ghi đè auth hiện có, inject `@CurrentUser`.
   * `IdempotencyFilterTest` & `RedisIdempotencyStoreTest`: dùng `InMemory` fake store và mock `StringRedisTemplate` kiểm tra miss->save, replay (`Idempotency-Replayed: true`), xung đột payload (`409`), `IN_PROGRESS` (`409`), lỗi `500` giải phóng lock.
3. **`common-data-jpa`:** Unit test kiểm tra annotation `@Version` / `@MappedSuperclass` và state machine của `BaseOutboxEvent` (`markSent()`, `markRetryFailed()`).
4. **`common-messaging`:** Unit test `CommonKafkaAutoConfigurationTest` (verify `DefaultErrorHandler` bean & backoff/DLT config) và `IdempotentEventProcessorTest` (verify skip khi trùng `eventId`).

---

## 4. Tiêu chí Nghiệm thu (Acceptance Criteria)

1. Toàn bộ 4 module `common-core`, `common-web`, `common-data-jpa`, `common-messaging` biên dịch và pass 100% unit tests.
2. `cd backend; .\mvnw.cmd -B -ntp -DskipTests=false verify` pass toàn bộ 14 modules (không ảnh hưởng bất kỳ service hiện hữu nào).
3. Kiểm tra cây dependency của `api-gateway` (`.\mvnw.cmd -pl api-gateway dependency:tree`) xác nhận không kéo nhầm Servlet/JPA từ `platform-common`.

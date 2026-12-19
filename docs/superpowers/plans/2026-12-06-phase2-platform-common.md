# Phase 2: Service Base Libraries (`platform-common`) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Hoàn thiện logic cốt lõi và bộ unit test cho 4 thư viện dùng chung trong `backend/platform-common/` (`common-core`, `common-web`, `common-data-jpa`, `common-messaging`) kèm Spring Boot Auto-Configuration để sẵn sàng tích hợp vào các microservice ở Phase 3–5.

**Architecture:** `common-core` giữ thuần Java/Lombok để tương thích cả Reactive `api-gateway`; `common-web` cung cấp `GlobalExceptionHandler` (`ProblemDetail` RFC 7807), `GatewayIdentityFilter` + `@CurrentUser` + `DownstreamSecurityAutoConfiguration` (`@ConditionalOnMissingBean`), và `IdempotencyFilter` (`@Idempotent` + `RedisIdempotencyStore` optional); `common-data-jpa` cung cấp `BaseAuditableEntity` (`@Version`) và `BaseOutboxEvent` (`@MappedSuperclass`); `common-messaging` cung cấp `DefaultErrorHandler` (Exponential Backoff + `.DLT`) và `IdempotentEventProcessor`.

**Tech Stack:** Java 25, Spring Boot 4.1.1, Spring WebMVC, Spring Security, Spring Data JPA, Spring Data Redis (optional), Spring Kafka, JUnit 5, Mockito, MockMvc.

**Spec Reference:** [Phase 2 Design Specification](../specs/2026-12-06-phase2-platform-common-design.md) & [Backend Production Architecture](../../architecture/backend-production-architecture.md) (Mục 4 & Phase 2).

---

## File Structure

### `common-core`
- Modify: `backend/platform-common/common-core/pom.xml` (thêm `spring-boot-starter-test-classic` scope `test`)
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/IdentityHeaders.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/AuthenticatedUser.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/PageResponse.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/DomainEvent.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/DomainException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/BusinessValidationException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/ForbiddenException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/ResourceNotFoundException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/ConflictException.java`
- Create: `backend/platform-common/common-core/src/test/java/com/agriculture/common/core/CommonCoreContractsTest.java`

### `common-web`
- Modify: `backend/platform-common/common-web/pom.xml` (thêm `spring-tx`, `spring-boot-starter-data-redis` optional, `spring-boot-starter-webmvc-test` & `spring-boot-starter-security-test` scope `test`)
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/error/GlobalExceptionHandler.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/GatewayIdentityFilter.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/CurrentUser.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/CurrentUserArgumentResolver.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/DownstreamSecurityAutoConfiguration.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/Idempotent.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyStatus.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyRecord.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyStore.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/RedisIdempotencyStore.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyFilter.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/CommonWebAutoConfiguration.java`
- Create: `backend/platform-common/common-web/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/error/GlobalExceptionHandlerTest.java`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/security/GatewayIdentityFilterTest.java`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/security/CurrentUserArgumentResolverTest.java`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/idempotency/IdempotencyFilterTest.java`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/idempotency/RedisIdempotencyStoreTest.java`

### `common-data-jpa`
- Modify: `backend/platform-common/common-data-jpa/pom.xml` (thêm `spring-boot-starter-test-classic` scope `test`)
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/BaseAuditableEntity.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/OutboxStatus.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/BaseOutboxEvent.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/CommonJpaAutoConfiguration.java`
- Create: `backend/platform-common/common-data-jpa/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- Create: `backend/platform-common/common-data-jpa/src/test/java/com/agriculture/common/data/jpa/BaseOutboxEventTest.java`

### `common-messaging`
- Modify: `backend/platform-common/common-messaging/pom.xml` (thêm `spring-boot-starter-test-classic`, `spring-kafka-test` scope `test`)
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/KafkaMessagingConstants.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/KafkaErrorHandlingProperties.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/CommonKafkaAutoConfiguration.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/ProcessedEventStore.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/IdempotentEventProcessor.java`
- Create: `backend/platform-common/common-messaging/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- Create: `backend/platform-common/common-messaging/src/test/java/com/agriculture/common/messaging/CommonKafkaAutoConfigurationTest.java`
- Create: `backend/platform-common/common-messaging/src/test/java/com/agriculture/common/messaging/IdempotentEventProcessorTest.java`

---

### Task 1: Hoàn thiện `common-core` theo TDD

**Files:**
- Modify: `backend/platform-common/common-core/pom.xml`
- Create: `backend/platform-common/common-core/src/test/java/com/agriculture/common/core/CommonCoreContractsTest.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/IdentityHeaders.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/AuthenticatedUser.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/PageResponse.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/DomainEvent.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/DomainException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/BusinessValidationException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/ForbiddenException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/ResourceNotFoundException.java`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/exception/ConflictException.java`

- [ ] **Step 1: Thêm `spring-boot-starter-test-classic` (`scope=test`) vào `backend/platform-common/common-core/pom.xml`**

```xml
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
```

- [ ] **Step 2: Viết failing test `CommonCoreContractsTest.java`**

```java
package com.agriculture.common.core;

import com.agriculture.common.core.exception.BusinessValidationException;
import com.agriculture.common.core.exception.ConflictException;
import com.agriculture.common.core.exception.ForbiddenException;
import com.agriculture.common.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CommonCoreContractsTest {

    @Test
    void authenticatedUserNormalizesRolesAndChecksAdmin() {
        AuthenticatedUser user = new AuthenticatedUser(42L, "alice", Set.of("USER", "ROLE_ADMIN"));

        assertThat(user.hasRole("USER")).isTrue();
        assertThat(user.hasRole("ROLE_USER")).isTrue();
        assertThat(user.hasRole("ADMIN")).isTrue();
        assertThat(user.isAdmin()).isTrue();
        assertThat(user.hasRole("EXPERT")).isFalse();
    }

    @Test
    void pageResponseClampsSizeAndComputesPaginationMetadata() {
        assertThat(PageResponse.clampPageSize(0)).isEqualTo(PageResponse.DEFAULT_PAGE_SIZE);
        assertThat(PageResponse.clampPageSize(500)).isEqualTo(PageResponse.MAX_PAGE_SIZE);
        assertThat(PageResponse.clampPageSize(15)).isEqualTo(15);

        PageResponse<String> page = PageResponse.of(List.of("a", "b"), 0, 2, 5);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.hasNext()).isTrue();

        PageResponse<String> lastPage = PageResponse.of(List.of("e"), 2, 2, 5);
        assertThat(lastPage.hasNext()).isFalse();
    }

    @Test
    void domainEventGeneratesIdAndTimestamp() {
        DomainEvent<String> event = DomainEvent.create("CROP_LOG_CREATED", 1, "trace-123", "payload");

        assertThat(event.eventId()).isNotBlank();
        assertThat(event.eventType()).isEqualTo("CROP_LOG_CREATED");
        assertThat(event.schemaVersion()).isEqualTo(1);
        assertThat(event.traceId()).isEqualTo("trace-123");
        assertThat(event.occurredAt()).isNotNull();
        assertThat(event.payload()).isEqualTo("payload");
    }

    @Test
    void domainExceptionsCarryExpectedStatusAndCodes() {
        assertThat(new BusinessValidationException("bad input").getStatus()).isEqualTo(400);
        assertThat(new ForbiddenException("denied").getStatus()).isEqualTo(403);
        assertThat(new ResourceNotFoundException("missing").getStatus()).isEqualTo(404);
        assertThat(new ConflictException("stale").getStatus()).isEqualTo(409);
    }
}
```

- [ ] **Step 3: Chạy test xác nhận FAIL (chưa có các class trong `common-core`)**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-core test
```
Expected: `COMPILATION ERROR` (`cannot find symbol`).

- [ ] **Step 4: Cài đặt các class trong `common-core`**

`IdentityHeaders.java`:
```java
package com.agriculture.common.core;

/**
 * Standard HTTP header names propagated across API Gateway and downstream services.
 */
public final class IdentityHeaders {
    public static final String USER_ID = "X-User-Id";
    public static final String USERNAME = "X-Username";
    public static final String ROLES = "X-Roles";
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private IdentityHeaders() {
    }
}
```

`AuthenticatedUser.java`:
```java
package com.agriculture.common.core;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Immutable representation of an authenticated caller verified by API Gateway.
 */
public record AuthenticatedUser(Long id, String username, Set<String> roles) {

    public AuthenticatedUser {
        roles = roles == null
                ? Set.of()
                : roles.stream()
                        .filter(role -> role != null && !role.isBlank())
                        .map(AuthenticatedUser::normalizeRole)
                        .collect(Collectors.toUnmodifiableSet());
    }

    public boolean hasRole(String role) {
        if (role == null || role.isBlank()) {
            return false;
        }
        return roles.contains(normalizeRole(role));
    }

    public boolean isAdmin() {
        return hasRole("ROLE_ADMIN");
    }

    public static String normalizeRole(String role) {
        String trimmed = role.trim().toUpperCase(Locale.ROOT);
        return trimmed.startsWith("ROLE_") ? trimmed : "ROLE_" + trimmed;
    }
}
```

`PageResponse.java`:
```java
package com.agriculture.common.core;

import java.util.List;

/**
 * Standard paginated list wrapper enforcing bounded page sizes.
 */
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext
) {
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public PageResponse {
        items = items == null ? List.of() : List.copyOf(items);
    }

    public static int clampPageSize(int requestedSize) {
        if (requestedSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(requestedSize, MAX_PAGE_SIZE);
    }

    public static <T> PageResponse<T> of(List<T> items, int page, int size, long totalElements) {
        int safeSize = Math.max(1, size);
        int safePage = Math.max(0, page);
        int totalPages = totalElements <= 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        boolean hasNext = safePage + 1 < totalPages;
        return new PageResponse<>(items, safePage, safeSize, totalElements, totalPages, hasNext);
    }
}
```

`DomainEvent.java`:
```java
package com.agriculture.common.core;

import java.time.Instant;
import java.util.UUID;

/**
 * Standard event envelope for asynchronous Kafka messaging.
 */
public record DomainEvent<T>(
        String eventId,
        String eventType,
        int schemaVersion,
        Instant occurredAt,
        String traceId,
        T payload
) {
    public static <T> DomainEvent<T> create(String eventType, int schemaVersion, String traceId, T payload) {
        return new DomainEvent<>(
                UUID.randomUUID().toString(),
                eventType,
                schemaVersion,
                Instant.now(),
                traceId,
                payload
        );
    }
}
```

`DomainException.java`:
```java
package com.agriculture.common.core.exception;

/**
 * Base runtime exception carrying HTTP status and machine-readable error code.
 */
public abstract class DomainException extends RuntimeException {
    private final int status;
    private final String errorCode;

    protected DomainException(int status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public int getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
```

`BusinessValidationException.java`:
```java
package com.agriculture.common.core.exception;

public class BusinessValidationException extends DomainException {
    public BusinessValidationException(String message) {
        super(400, "VALIDATION_ERROR", message);
    }

    public BusinessValidationException(String errorCode, String message) {
        super(400, errorCode, message);
    }
}
```

`ForbiddenException.java`:
```java
package com.agriculture.common.core.exception;

public class ForbiddenException extends DomainException {
    public ForbiddenException(String message) {
        super(403, "FORBIDDEN", message);
    }
}
```

`ResourceNotFoundException.java`:
```java
package com.agriculture.common.core.exception;

public class ResourceNotFoundException extends DomainException {
    public ResourceNotFoundException(String message) {
        super(404, "RESOURCE_NOT_FOUND", message);
    }
}
```

`ConflictException.java`:
```java
package com.agriculture.common.core.exception;

public class ConflictException extends DomainException {
    public ConflictException(String message) {
        super(409, "CONFLICT", message);
    }

    public ConflictException(String errorCode, String message) {
        super(409, errorCode, message);
    }
}
```

- [ ] **Step 5: Chạy test xác nhận PASS và Commit `common-core`**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-core test
```
Expected: `Tests run: 4, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

```powershell
git add backend/platform-common/common-core
git commit -m "feat(common-core): add AuthenticatedUser, PageResponse, DomainEvent and DomainException hierarchy"
```

---

### Task 2: `common-web` Phần 1 — `GlobalExceptionHandler` (RFC 7807 `ProblemDetail`) theo TDD

**Files:**
- Modify: `backend/platform-common/common-web/pom.xml`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/error/GlobalExceptionHandlerTest.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/error/GlobalExceptionHandler.java`

- [ ] **Step 1: Cập nhật `backend/platform-common/common-web/pom.xml`**

Thêm `spring-tx`, `spring-boot-starter-data-redis` (`optional=true`), `spring-boot-starter-webmvc-test` (`scope=test`), `spring-boot-starter-security-test` (`scope=test`):
```xml
    <dependency>
      <groupId>org.springframework</groupId>
      <artifactId>spring-tx</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-redis</artifactId>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc-test</artifactId>
      <scope>test</scope>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-security-test</artifactId>
      <scope>test</scope>
    </dependency>
```

- [ ] **Step 2: Viết failing test `GlobalExceptionHandlerTest.java`**

```java
package com.agriculture.common.web.error;

import com.agriculture.common.core.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void returns404ProblemDetailWithTraceId() throws Exception {
        MDC.put("traceId", "trace-abc-123");
        try {
            mockMvc.perform(get("/test/not-found"))
                    .andExpect(status().isNotFound())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                    .andExpect(jsonPath("$.status").isEqualTo(404))
                    .andExpect(jsonPath("$.errorCode").isEqualTo("RESOURCE_NOT_FOUND"))
                    .andExpect(jsonPath("$.traceId").isEqualTo("trace-abc-123"))
                    .andExpect(jsonPath("$.detail").isEqualTo("Plot 99 not found"));
        } finally {
            MDC.clear();
        }
    }

    @Test
    void returns400WithFieldErrorsOnValidationFailure() throws Exception {
        mockMvc.perform(post("/test/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errorCode").isEqualTo("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.name").isNotEmpty());
    }

    @Test
    void returns409OnOptimisticLockingFailure() throws Exception {
        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").isEqualTo("CONFLICT"));
    }

    @Test
    void returns403OnAccessDenied() throws Exception {
        mockMvc.perform(get("/test/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").isEqualTo("ACCESS_DENIED"));
    }

    @Test
    void returns400OnMissingRequiredHeader() throws Exception {
        mockMvc.perform(get("/test/header"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").isEqualTo("BAD_REQUEST"));
    }

    @Test
    void hidesInternalDetailsOnUnhandledException() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.errorCode").isEqualTo("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").isEqualTo("An unexpected internal error occurred"));
    }

    record SamplePayload(@NotBlank(message = "must not be blank") String name) {
    }

    @RestController
    static class TestController {
        @GetMapping("/test/not-found")
        String notFound() {
            throw new ResourceNotFoundException("Plot 99 not found");
        }

        @PostMapping("/test/validate")
        String validate(@Valid @RequestBody SamplePayload payload) {
            return payload.name();
        }

        @GetMapping("/test/conflict")
        String conflict() {
            throw new OptimisticLockingFailureException("stale version");
        }

        @GetMapping("/test/forbidden")
        String forbidden() {
            throw new AccessDeniedException("not owner");
        }

        @GetMapping("/test/header")
        String header(@RequestHeader("X-User-Id") Long userId) {
            return String.valueOf(userId);
        }

        @GetMapping("/test/boom")
        String boom() {
            throw new IllegalStateException("secret db password");
        }
    }
}
```

- [ ] **Step 3: Chạy test xác nhận FAIL**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-web -am -Dtest=GlobalExceptionHandlerTest test
```
Expected: `COMPILATION ERROR` (`cannot find symbol: class GlobalExceptionHandler`).

- [ ] **Step 4: Cài đặt `GlobalExceptionHandler.java`**

```java
package com.agriculture.common.web.error;

import com.agriculture.common.core.exception.DomainException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Centralized RFC 7807 ProblemDetail exception handler for servlet microservices.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ProblemDetail> handleDomainException(DomainException ex) {
        HttpStatus status = HttpStatus.resolve(ex.getStatus());
        HttpStatus effectiveStatus = status != null ? status : HttpStatus.BAD_REQUEST;
        return buildResponse(effectiveStatus, effectiveStatus.getReasonPhrase(), ex.getMessage(), ex.getErrorCode(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidationException(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return buildResponse(
                HttpStatus.BAD_REQUEST,
                "Validation Failed",
                "Request validation failed",
                "VALIDATION_ERROR",
                fieldErrors
        );
    }

    @ExceptionHandler({
            ConstraintViolationException.class,
            MissingRequestHeaderException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<ProblemDetail> handleBadRequest(Exception ex) {
        return buildResponse(HttpStatus.BAD_REQUEST, "Bad Request", ex.getMessage(), "BAD_REQUEST", null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        return buildResponse(HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to access this resource", "ACCESS_DENIED", null);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ProblemDetail> handleOptimisticLock(OptimisticLockingFailureException ex) {
        return buildResponse(
                HttpStatus.CONFLICT,
                "Conflict",
                "The resource was updated concurrently by another request. Please refresh and retry.",
                "CONFLICT",
                null
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
        LOGGER.error("Unhandled exception [traceId={}]", MDC.get("traceId"), ex);
        return buildResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected internal error occurred",
                "INTERNAL_ERROR",
                null
        );
    }

    private ResponseEntity<ProblemDetail> buildResponse(
            HttpStatus status,
            String title,
            String detail,
            String errorCode,
            Map<String, String> fieldErrors
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setProperty("errorCode", errorCode);
        problem.setProperty("timestamp", Instant.now().toString());

        String traceId = MDC.get("traceId");
        if (traceId != null && !traceId.isBlank()) {
            problem.setProperty("traceId", traceId);
        }
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            problem.setProperty("fieldErrors", fieldErrors);
        }

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }
}
```

- [ ] **Step 5: Chạy test xác nhận PASS và Commit**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-web -am -Dtest=GlobalExceptionHandlerTest test
```
Expected: `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

```powershell
git add backend/platform-common/common-web/pom.xml backend/platform-common/common-web/src/main/java/com/agriculture/common/web/error backend/platform-common/common-web/src/test/java/com/agriculture/common/web/error
git commit -m "feat(common-web): add RFC 7807 GlobalExceptionHandler with traceId and concurrency mapping"
```

---

### Task 3: `common-web` Phần 2 — `GatewayIdentityFilter`, `@CurrentUser` & `DownstreamSecurityAutoConfiguration` theo TDD

**Files:**
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/security/GatewayIdentityFilterTest.java`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/security/CurrentUserArgumentResolverTest.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/GatewayIdentityFilter.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/CurrentUser.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/CurrentUserArgumentResolver.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security/DownstreamSecurityAutoConfiguration.java`

- [ ] **Step 1: Viết failing tests `GatewayIdentityFilterTest.java` và `CurrentUserArgumentResolverTest.java`**

`GatewayIdentityFilterTest.java`:
```java
package com.agriculture.common.web.security;

import com.agriculture.common.core.AuthenticatedUser;
import com.agriculture.common.core.IdentityHeaders;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GatewayIdentityFilterTest {

    private final GatewayIdentityFilter filter = new GatewayIdentityFilter();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void populatesSecurityContextFromGatewayHeaders() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/crops/plots");
        request.addHeader(IdentityHeaders.USER_ID, "42");
        request.addHeader(IdentityHeaders.USERNAME, "alice");
        request.addHeader(IdentityHeaders.ROLES, "USER, ROLE_FARMER");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        assertThat(auth.getPrincipal()).isInstanceOf(AuthenticatedUser.class);
        AuthenticatedUser user = (AuthenticatedUser) auth.getPrincipal();
        assertThat(user.id()).isEqualTo(42L);
        assertThat(user.username()).isEqualTo("alice");
        assertThat(user.roles()).containsExactlyInAnyOrder("ROLE_USER", "ROLE_FARMER");
        assertThat(auth.getAuthorities()).extracting("authority")
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_FARMER");
    }

    @Test
    void ignoresInvalidOrMissingUserIdHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/crops/plots");
        request.addHeader(IdentityHeaders.USER_ID, "not-a-number");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void doesNotOverrideExistingAuthentication() throws Exception {
        var existing = new UsernamePasswordAuthenticationToken("existing-user", null, List.of());
        SecurityContextHolder.getContext().setAuthentication(existing);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/logout");
        request.addHeader(IdentityHeaders.USER_ID, "99");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing);
    }
}
```

`CurrentUserArgumentResolverTest.java`:
```java
package com.agriculture.common.web.security;

import com.agriculture.common.core.AuthenticatedUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CurrentUserArgumentResolverTest {

    private final CurrentUserArgumentResolver resolver = new CurrentUserArgumentResolver();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void supportsCurrentUserAnnotatedAuthenticatedUserParameter() throws Exception {
        Method method = DummyController.class.getDeclaredMethod("requiredUser", AuthenticatedUser.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        assertThat(resolver.supportsParameter(parameter)).isTrue();
    }

    @Test
    void resolvesAuthenticatedUserFromSecurityContext() throws Exception {
        AuthenticatedUser expected = new AuthenticatedUser(7L, "farmer", Set.of("ROLE_USER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(expected, null, List.of()));

        Method method = DummyController.class.getDeclaredMethod("requiredUser", AuthenticatedUser.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        Object resolved = resolver.resolveArgument(parameter, null, null, null);
        assertThat(resolved).isEqualTo(expected);
    }

    @Test
    void throwsAccessDeniedWhenUnauthenticatedAndRequired() throws Exception {
        Method method = DummyController.class.getDeclaredMethod("requiredUser", AuthenticatedUser.class);
        MethodParameter parameter = new MethodParameter(method, 0);

        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, null, null))
                .isInstanceOf(AccessDeniedException.class);
    }

    static class DummyController {
        void requiredUser(@CurrentUser AuthenticatedUser user) {
        }
    }
}
```

- [ ] **Step 2: Chạy test xác nhận FAIL**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-web -am -Dtest="GatewayIdentityFilterTest,CurrentUserArgumentResolverTest" test
```
Expected: `COMPILATION ERROR`.

- [ ] **Step 3: Cài đặt `GatewayIdentityFilter`, `@CurrentUser`, `CurrentUserArgumentResolver`, `DownstreamSecurityAutoConfiguration`**

`GatewayIdentityFilter.java`:
```java
package com.agriculture.common.web.security;

import com.agriculture.common.core.AuthenticatedUser;
import com.agriculture.common.core.IdentityHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Populates Spring SecurityContext from verified identity headers injected by API Gateway.
 */
public class GatewayIdentityFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(GatewayIdentityFilter.class);

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String userIdHeader = request.getHeader(IdentityHeaders.USER_ID);
            if (userIdHeader != null && !userIdHeader.isBlank()) {
                try {
                    Long userId = Long.parseLong(userIdHeader.trim());
                    String username = request.getHeader(IdentityHeaders.USERNAME);
                    String rolesHeader = request.getHeader(IdentityHeaders.ROLES);

                    Set<String> roles = parseRoles(rolesHeader);
                    AuthenticatedUser principal = new AuthenticatedUser(
                            userId,
                            username != null ? username.trim() : "",
                            roles
                    );

                    var authorities = principal.roles().stream()
                            .map(SimpleGrantedAuthority::new)
                            .toList();

                    var authentication = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                } catch (NumberFormatException ex) {
                    LOGGER.warn("Ignoring invalid {} header value: {}", IdentityHeaders.USER_ID, userIdHeader);
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private static Set<String> parseRoles(String rolesHeader) {
        if (rolesHeader == null || rolesHeader.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(rolesHeader.split(","))
                .map(String::trim)
                .filter(role -> !role.isEmpty())
                .map(AuthenticatedUser::normalizeRole)
                .collect(Collectors.toUnmodifiableSet());
    }
}
```

`CurrentUser.java`:
```java
package com.agriculture.common.web.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Injects the current AuthenticatedUser resolved from SecurityContext into a controller parameter.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface CurrentUser {
    boolean required() default true;
}
```

`CurrentUserArgumentResolver.java`:
```java
package com.agriculture.common.web.security;

import com.agriculture.common.core.AuthenticatedUser;
import org.springframework.core.MethodParameter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Resolves @CurrentUser controller arguments from SecurityContextHolder.
 */
public class CurrentUserArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentUser.class)
                && AuthenticatedUser.class.isAssignableFrom(parameter.getParameterType());
    }

    @Override
    public Object resolveArgument(
            MethodParameter parameter,
            ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest,
            WebDataBinderFactory binderFactory
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user;
        }
        CurrentUser annotation = parameter.getParameterAnnotation(CurrentUser.class);
        if (annotation == null || annotation.required()) {
            throw new AccessDeniedException("Authenticated user identity is required");
        }
        return null;
    }
}
```

`DownstreamSecurityAutoConfiguration.java`:
```java
package com.agriculture.common.web.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;

/**
 * Default Spring Security configuration for downstream Trust Model A microservices.
 */
@AutoConfiguration
@EnableMethodSecurity
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class DownstreamSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public GatewayIdentityFilter gatewayIdentityFilter() {
        return new GatewayIdentityFilter();
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain downstreamSecurityFilterChain(
            HttpSecurity http,
            GatewayIdentityFilter gatewayIdentityFilter
    ) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> writeProblem(
                                res, HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication identity header is missing or invalid"))
                        .accessDeniedHandler((req, res, accessEx) -> writeProblem(
                                res, HttpStatus.FORBIDDEN, "Forbidden", "You do not have permission to access this resource")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/error").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(gatewayIdentityFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private static void writeProblem(
            HttpServletResponse response,
            HttpStatus status,
            String title,
            String detail
    ) throws java.io.IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String body = "{\"status\":" + status.value() + ",\"title\":\"" + title + "\",\"detail\":\"" + detail + "\"}";
        response.getWriter().write(body);
    }
}
```

- [ ] **Step 4: Chạy test xác nhận PASS và Commit**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-web -am -Dtest="GatewayIdentityFilterTest,CurrentUserArgumentResolverTest" test
```
Expected: `Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

```powershell
git add backend/platform-common/common-web/src/main/java/com/agriculture/common/web/security backend/platform-common/common-web/src/test/java/com/agriculture/common/web/security
git commit -m "feat(common-web): add GatewayIdentityFilter, @CurrentUser and DownstreamSecurityAutoConfiguration"
```

---

### Task 4: `common-web` Phần 3 — HTTP Idempotency (`@Idempotent`, `RedisIdempotencyStore`, `IdempotencyFilter`) & `AutoConfiguration.imports` theo TDD

**Files:**
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/idempotency/IdempotencyFilterTest.java`
- Create: `backend/platform-common/common-web/src/test/java/com/agriculture/common/web/idempotency/RedisIdempotencyStoreTest.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/Idempotent.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyStatus.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyRecord.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyStore.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/RedisIdempotencyStore.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/idempotency/IdempotencyFilter.java`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/CommonWebAutoConfiguration.java`
- Create: `backend/platform-common/common-web/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

- [ ] **Step 1: Viết failing tests `IdempotencyFilterTest.java` và `RedisIdempotencyStoreTest.java`**

`IdempotencyFilterTest.java`:
```java
package com.agriculture.common.web.idempotency;

import com.agriculture.common.core.IdentityHeaders;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdempotencyFilterTest {

    private InMemoryIdempotencyStore store;
    private RequestMappingHandlerMapping handlerMapping;
    private IdempotencyFilter filter;

    @BeforeEach
    void setUp() throws Exception {
        store = new InMemoryIdempotencyStore();
        handlerMapping = mock(RequestMappingHandlerMapping.class);
        HandlerMethod handlerMethod = new HandlerMethod(
                new SampleEndpoint(),
                SampleEndpoint.class.getDeclaredMethod("createPlot")
        );
        when(handlerMapping.getHandler(any())).thenReturn(new HandlerExecutionChain(handlerMethod));
        filter = new IdempotencyFilter(store, handlerMapping, "crop-service");
    }

    @Test
    void cachesFirstExecutionAndReplaysWithSameKeyAndBody() throws Exception {
        AtomicInteger executions = new AtomicInteger(0);
        FilterChain chain = (req, res) -> {
            executions.incrementAndGet();
            req.getInputStream().readAllBytes();
            res.setStatus(201);
            res.setContentType("application/json");
            res.getWriter().write("{\"id\":10}");
        };

        MockHttpServletRequest firstReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        firstReq.addHeader(IdentityHeaders.USER_ID, "42");
        firstReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-1");
        firstReq.setContent("{\"name\":\"Plot A\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse firstRes = new MockHttpServletResponse();

        filter.doFilter(firstReq, firstRes, chain);

        assertThat(firstRes.getStatus()).isEqualTo(201);
        assertThat(firstRes.getContentAsString()).isEqualTo("{\"id\":10}");
        assertThat(executions.get()).isEqualTo(1);

        MockHttpServletRequest secondReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        secondReq.addHeader(IdentityHeaders.USER_ID, "42");
        secondReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-1");
        secondReq.setContent("{\"name\":\"Plot A\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse secondRes = new MockHttpServletResponse();

        filter.doFilter(secondReq, secondRes, chain);

        assertThat(secondRes.getStatus()).isEqualTo(201);
        assertThat(secondRes.getHeader("Idempotency-Replayed")).isEqualTo("true");
        assertThat(secondRes.getContentAsString()).isEqualTo("{\"id\":10}");
        assertThat(executions.get()).isEqualTo(1);
    }

    @Test
    void returns409WhenSameKeyReusedWithDifferentPayload() throws Exception {
        FilterChain chain = (req, res) -> {
            req.getInputStream().readAllBytes();
            res.setStatus(201);
            res.getWriter().write("{\"id\":10}");
        };

        MockHttpServletRequest firstReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        firstReq.addHeader(IdentityHeaders.USER_ID, "42");
        firstReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-2");
        firstReq.setContent("{\"name\":\"Plot A\"}".getBytes(StandardCharsets.UTF_8));
        filter.doFilter(firstReq, new MockHttpServletResponse(), chain);

        MockHttpServletRequest secondReq = new MockHttpServletRequest("POST", "/api/crops/plots");
        secondReq.addHeader(IdentityHeaders.USER_ID, "42");
        secondReq.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-2");
        secondReq.setContent("{\"name\":\"Plot B\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse secondRes = new MockHttpServletResponse();

        filter.doFilter(secondReq, secondRes, chain);

        assertThat(secondRes.getStatus()).isEqualTo(409);
    }

    @Test
    void releasesLockWhenDownstreamReturns500() throws Exception {
        FilterChain failingChain = (req, res) -> {
            req.getInputStream().readAllBytes();
            res.setStatus(500);
        };

        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/crops/plots");
        req.addHeader(IdentityHeaders.USER_ID, "42");
        req.addHeader(IdentityHeaders.IDEMPOTENCY_KEY, "key-500");
        req.setContent("{}".getBytes(StandardCharsets.UTF_8));

        filter.doFilter(req, new MockHttpServletResponse(), failingChain);

        assertThat(store.find("idem:crop-service:42:POST:/api/crops/plots:key-500")).isEmpty();
    }

    static class SampleEndpoint {
        @Idempotent
        public void createPlot() {
        }
    }

    static class InMemoryIdempotencyStore implements IdempotencyStore {
        private final Map<String, IdempotencyRecord> map = new ConcurrentHashMap<>();

        @Override
        public boolean tryAcquire(String key, String requestHash, Duration ttl) {
            return map.putIfAbsent(key, new IdempotencyRecord(
                    IdempotencyStatus.IN_PROGRESS, requestHash, 0, null, null)) == null;
        }

        @Override
        public Optional<IdempotencyRecord> find(String key) {
            return Optional.ofNullable(map.get(key));
        }

        @Override
        public void saveCompleted(String key, IdempotencyRecord record, Duration ttl) {
            map.put(key, record);
        }

        @Override
        public void release(String key) {
            map.remove(key);
        }
    }
}
```

`RedisIdempotencyStoreTest.java`:
```java
package com.agriculture.common.web.idempotency;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisIdempotencyStoreTest {

    @Test
    @SuppressWarnings("unchecked")
    void acquiresSavesAndDecodesCompletedRecord() {
        StringRedisTemplate template = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(template.opsForValue()).thenReturn(ops);
        when(ops.setIfAbsent(eq("k1"), anyString(), eq(Duration.ofSeconds(60)))).thenReturn(Boolean.TRUE);

        RedisIdempotencyStore store = new RedisIdempotencyStore(template);
        assertThat(store.tryAcquire("k1", "hash123", Duration.ofSeconds(60))).isTrue();

        IdempotencyRecord completed = new IdempotencyRecord(
                IdempotencyStatus.COMPLETED, "hash123", 201, "application/json", "eyJpZCI6MX0=");
        store.saveCompleted("k1", completed, Duration.ofSeconds(60));
        verify(ops).set(eq("k1"), eq("COMPLETED|hash123|201|application/json|eyJpZCI6MX0="), eq(Duration.ofSeconds(60)));

        when(ops.get("k1")).thenReturn("COMPLETED|hash123|201|application/json|eyJpZCI6MX0=");
        Optional<IdempotencyRecord> loaded = store.find("k1");
        assertThat(loaded).contains(completed);
    }
}
```

- [ ] **Step 2: Chạy test xác nhận FAIL**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-web -am -Dtest="IdempotencyFilterTest,RedisIdempotencyStoreTest" test
```
Expected: `COMPILATION ERROR`.

- [ ] **Step 3: Cài đặt Idempotency classes, `CommonWebAutoConfiguration` và `AutoConfiguration.imports`**

`Idempotent.java`:
```java
package com.agriculture.common.web.idempotency;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller endpoint as idempotent using the Idempotency-Key request header.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {
    long ttlSeconds() default 86400L;

    boolean required() default false;
}
```

`IdempotencyStatus.java`:
```java
package com.agriculture.common.web.idempotency;

public enum IdempotencyStatus {
    IN_PROGRESS,
    COMPLETED
}
```

`IdempotencyRecord.java`:
```java
package com.agriculture.common.web.idempotency;

public record IdempotencyRecord(
        IdempotencyStatus status,
        String requestHash,
        int httpStatus,
        String contentType,
        String responseBodyBase64
) {
}
```

`IdempotencyStore.java`:
```java
package com.agriculture.common.web.idempotency;

import java.time.Duration;
import java.util.Optional;

public interface IdempotencyStore {
    boolean tryAcquire(String key, String requestHash, Duration ttl);

    Optional<IdempotencyRecord> find(String key);

    void saveCompleted(String key, IdempotencyRecord record, Duration ttl);

    void release(String key);
}
```

`RedisIdempotencyStore.java`:
```java
package com.agriculture.common.web.idempotency;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Optional;

/**
 * Redis-backed IdempotencyStore using atomic SET NX EX semantics.
 */
public class RedisIdempotencyStore implements IdempotencyStore {

    private final StringRedisTemplate redisTemplate;

    public RedisIdempotencyStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryAcquire(String key, String requestHash, Duration ttl) {
        String encoded = encode(new IdempotencyRecord(IdempotencyStatus.IN_PROGRESS, requestHash, 0, "", ""));
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, encoded, ttl);
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public Optional<IdempotencyRecord> find(String key) {
        String raw = redisTemplate.opsForValue().get(key);
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(decode(raw));
    }

    @Override
    public void saveCompleted(String key, IdempotencyRecord record, Duration ttl) {
        redisTemplate.opsForValue().set(key, encode(record), ttl);
    }

    @Override
    public void release(String key) {
        redisTemplate.delete(key);
    }

    private static String encode(IdempotencyRecord record) {
        String ct = record.contentType() == null ? "" : record.contentType().replace("|", "");
        String body = record.responseBodyBase64() == null ? "" : record.responseBodyBase64();
        return record.status().name() + "|" + record.requestHash() + "|" + record.httpStatus() + "|" + ct + "|" + body;
    }

    private static IdempotencyRecord decode(String raw) {
        String[] parts = raw.split("\\|", 5);
        if (parts.length < 5) {
            return null;
        }
        return new IdempotencyRecord(
                IdempotencyStatus.valueOf(parts[0]),
                parts[1],
                Integer.parseInt(parts[2]),
                parts[3].isEmpty() ? null : parts[3],
                parts[4].isEmpty() ? null : parts[4]
        );
    }
}
```

`IdempotencyFilter.java`:
```java
package com.agriculture.common.web.idempotency;

import com.agriculture.common.core.IdentityHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Enforces HTTP request idempotency for endpoints annotated with @Idempotent.
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    private final IdempotencyStore store;
    private final RequestMappingHandlerMapping handlerMapping;
    private final String serviceName;

    public IdempotencyFilter(
            IdempotencyStore store,
            RequestMappingHandlerMapping handlerMapping,
            String serviceName
    ) {
        this.store = store;
        this.handlerMapping = handlerMapping;
        this.serviceName = serviceName;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Idempotent idempotent = resolveAnnotation(request);
        if (idempotent == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String idempotencyKey = request.getHeader(IdentityHeaders.IDEMPOTENCY_KEY);
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            if (idempotent.required()) {
                writeProblem(response, HttpStatus.BAD_REQUEST, "Bad Request",
                        "Missing required header: " + IdentityHeaders.IDEMPOTENCY_KEY, "MISSING_IDEMPOTENCY_KEY");
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }

        CachedBodyHttpServletRequest wrappedRequest = new CachedBodyHttpServletRequest(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

        String userKey = request.getHeader(IdentityHeaders.USER_ID);
        String actor = (userKey != null && !userKey.isBlank()) ? userKey.trim() : "anon";
        String storeKey = "idem:" + serviceName + ":" + actor + ":" + request.getMethod() + ":" + request.getRequestURI() + ":" + idempotencyKey.trim();

        String requestHash = sha256(wrappedRequest.getCachedBody());
        Duration ttl = Duration.ofSeconds(idempotent.ttlSeconds());

        if (!store.tryAcquire(storeKey, requestHash, ttl)) {
            Optional<IdempotencyRecord> existing = store.find(storeKey);
            if (existing.isEmpty() || existing.get().status() == IdempotencyStatus.IN_PROGRESS) {
                writeProblem(response, HttpStatus.CONFLICT, "Conflict",
                        "A request with this Idempotency-Key is currently in progress", "IDEMPOTENCY_IN_PROGRESS");
                return;
            }
            IdempotencyRecord record = existing.get();
            if (!requestHash.equals(record.requestHash())) {
                writeProblem(response, HttpStatus.CONFLICT, "Conflict",
                        "Idempotency-Key was already used with a different request payload", "IDEMPOTENCY_KEY_REUSED");
                return;
            }
            replayResponse(response, record);
            return;
        }

        try {
            filterChain.doFilter(wrappedRequest, wrappedResponse);
            int status = wrappedResponse.getStatus();
            if (status >= 500) {
                store.release(storeKey);
            } else {
                byte[] resBytes = wrappedResponse.getContentAsByteArray();
                IdempotencyRecord completed = new IdempotencyRecord(
                        IdempotencyStatus.COMPLETED,
                        requestHash,
                        status,
                        wrappedResponse.getContentType(),
                        Base64.getEncoder().encodeToString(resBytes)
                );
                store.saveCompleted(storeKey, completed, ttl);
            }
            wrappedResponse.copyBodyToResponse();
        } catch (Throwable ex) {
            store.release(storeKey);
            throw ex;
        }
    }

    private Idempotent resolveAnnotation(HttpServletRequest request) {
        try {
            HandlerExecutionChain chain = handlerMapping.getHandler(request);
            if (chain != null && chain.getHandler() instanceof HandlerMethod handlerMethod) {
                return handlerMethod.getMethodAnnotation(Idempotent.class);
            }
        } catch (Exception ignored) {
            // Let standard MVC/Security flow handle unmapped or error requests
        }
        return null;
    }

    private static void replayResponse(HttpServletResponse response, IdempotencyRecord record) throws IOException {
        response.setStatus(record.httpStatus());
        if (record.contentType() != null) {
            response.setContentType(record.contentType());
        }
        response.setHeader("Idempotency-Replayed", "true");
        if (record.responseBodyBase64() != null && !record.responseBodyBase64().isEmpty()) {
            byte[] bytes = Base64.getDecoder().decode(record.responseBodyBase64());
            response.getOutputStream().write(bytes);
        }
    }

    private static void writeProblem(
            HttpServletResponse response,
            HttpStatus status,
            String title,
            String detail,
            String errorCode
    ) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String body = "{\"status\":" + status.value() + ",\"title\":\"" + title + "\",\"detail\":\"" + detail
                + "\",\"errorCode\":\"" + errorCode + "\"}";
        response.getWriter().write(body);
    }

    private static String sha256(byte[] payload) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(payload);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {
        private final byte[] cachedBody;

        private CachedBodyHttpServletRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.cachedBody = request.getInputStream().readAllBytes();
        }

        private byte[] getCachedBody() {
            return cachedBody;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(cachedBody);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return inputStream.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                }

                @Override
                public int read() {
                    return inputStream.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
```

`CommonWebAutoConfiguration.java`:
```java
package com.agriculture.common.web;

import com.agriculture.common.web.error.GlobalExceptionHandler;
import com.agriculture.common.web.idempotency.IdempotencyFilter;
import com.agriculture.common.web.idempotency.IdempotencyStore;
import com.agriculture.common.web.idempotency.RedisIdempotencyStore;
import com.agriculture.common.web.security.CurrentUserArgumentResolver;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class CommonWebAutoConfiguration implements WebMvcConfigurer {

    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler() {
        return new GlobalExceptionHandler();
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentUserArgumentResolver());
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(StringRedisTemplate.class)
    static class RedisIdempotencyConfiguration {
        @Bean
        @ConditionalOnBean(StringRedisTemplate.class)
        @ConditionalOnMissingBean(IdempotencyStore.class)
        public IdempotencyStore redisIdempotencyStore(StringRedisTemplate redisTemplate) {
            return new RedisIdempotencyStore(redisTemplate);
        }
    }

    @Bean
    @ConditionalOnBean(IdempotencyStore.class)
    @ConditionalOnMissingBean
    public IdempotencyFilter idempotencyFilter(
            IdempotencyStore idempotencyStore,
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping,
            @Value("${spring.application.name:service}") String serviceName
    ) {
        return new IdempotencyFilter(idempotencyStore, handlerMapping, serviceName);
    }
}
```

`backend/platform-common/common-web/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`:
```text
com.agriculture.common.web.CommonWebAutoConfiguration
com.agriculture.common.web.security.DownstreamSecurityAutoConfiguration
```

- [ ] **Step 4: Chạy toàn bộ tests của `common-web` xác nhận PASS và Commit**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-web -am test
```
Expected: Tất cả tests (`GlobalExceptionHandlerTest`, `GatewayIdentityFilterTest`, `CurrentUserArgumentResolverTest`, `IdempotencyFilterTest`, `RedisIdempotencyStoreTest`) pass, `BUILD SUCCESS`.

```powershell
git add backend/platform-common/common-web
git commit -m "feat(common-web): add HTTP idempotency filter, Redis store and auto-configuration"
```

---

### Task 5: Hoàn thiện `common-data-jpa` theo TDD

**Files:**
- Modify: `backend/platform-common/common-data-jpa/pom.xml`
- Create: `backend/platform-common/common-data-jpa/src/test/java/com/agriculture/common/data/jpa/BaseOutboxEventTest.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/BaseAuditableEntity.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/OutboxStatus.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/BaseOutboxEvent.java`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/CommonJpaAutoConfiguration.java`
- Create: `backend/platform-common/common-data-jpa/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

- [ ] **Step 1: Thêm `spring-boot-starter-test-classic` (`scope=test`) vào `backend/platform-common/common-data-jpa/pom.xml`**

```xml
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
```

- [ ] **Step 2: Viết failing test `BaseOutboxEventTest.java`**

```java
package com.agriculture.common.data.jpa;

import jakarta.persistence.Version;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class BaseOutboxEventTest {

    @Test
    void baseAuditableEntityDeclaresOptimisticVersionField() throws Exception {
        Field versionField = BaseAuditableEntity.class.getDeclaredField("version");
        assertThat(versionField.isAnnotationPresent(Version.class)).isTrue();
    }

    @Test
    void outboxEventTransitionsPendingRetryFailedAndSent() {
        TestOutboxEvent event = new TestOutboxEvent();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isZero();

        event.markRetryFailed("broker timeout", 2);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getLastError()).isEqualTo("broker timeout");

        event.markRetryFailed("broker still down", 2);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(event.getRetryCount()).isEqualTo(2);

        event.markSent();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(event.getPublishedAt()).isNotNull();
    }

    static class TestOutboxEvent extends BaseOutboxEvent {
    }
}
```

- [ ] **Step 3: Chạy test xác nhận FAIL**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-data-jpa -am test
```
Expected: `COMPILATION ERROR`.

- [ ] **Step 4: Cài đặt `BaseAuditableEntity`, `OutboxStatus`, `BaseOutboxEvent`, `CommonJpaAutoConfiguration` & `AutoConfiguration.imports`**

`BaseAuditableEntity.java`:
```java
package com.agriculture.common.data.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/**
 * Base mapped superclass providing JPA auditing timestamps and optimistic locking version.
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseAuditableEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version = 0L;
}
```

`OutboxStatus.java`:
```java
package com.agriculture.common.data.jpa;

public enum OutboxStatus {
    PENDING,
    SENT,
    FAILED
}
```

`BaseOutboxEvent.java`:
```java
package com.agriculture.common.data.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Base mapped superclass for Transactional Outbox event tables.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseOutboxEvent {

    @Column(name = "event_id", nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(name = "aggregate_type", nullable = false, length = 100)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false, length = 100)
    private String aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "topic", nullable = false, length = 150)
    private String topic;

    @Column(name = "payload", nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OutboxStatus status = OutboxStatus.PENDING;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "published_at")
    private Instant publishedAt;

    public void markSent() {
        this.status = OutboxStatus.SENT;
        this.publishedAt = Instant.now();
        this.lastError = null;
    }

    public void markRetryFailed(String errorMessage, int maxAttempts) {
        this.retryCount++;
        this.lastError = errorMessage != null && errorMessage.length() > 500
                ? errorMessage.substring(0, 500)
                : errorMessage;
        if (this.retryCount >= maxAttempts) {
            this.status = OutboxStatus.FAILED;
        }
    }
}
```

`CommonJpaAutoConfiguration.java`:
```java
package com.agriculture.common.data.jpa;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@AutoConfiguration
@ConditionalOnClass(EnableJpaAuditing.class)
@EnableJpaAuditing
public class CommonJpaAutoConfiguration {
}
```

`backend/platform-common/common-data-jpa/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`:
```text
com.agriculture.common.data.jpa.CommonJpaAutoConfiguration
```

- [ ] **Step 5: Chạy test xác nhận PASS và Commit**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-data-jpa -am test
```
Expected: `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

```powershell
git add backend/platform-common/common-data-jpa
git commit -m "feat(common-data-jpa): add BaseAuditableEntity, BaseOutboxEvent and JPA auditing auto-config"
```

---

### Task 6: Hoàn thiện `common-messaging` theo TDD & Kiểm chứng Toàn bộ Reactor

**Files:**
- Modify: `backend/platform-common/common-messaging/pom.xml`
- Create: `backend/platform-common/common-messaging/src/test/java/com/agriculture/common/messaging/CommonKafkaAutoConfigurationTest.java`
- Create: `backend/platform-common/common-messaging/src/test/java/com/agriculture/common/messaging/IdempotentEventProcessorTest.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/KafkaMessagingConstants.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/KafkaErrorHandlingProperties.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/CommonKafkaAutoConfiguration.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/ProcessedEventStore.java`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/IdempotentEventProcessor.java`
- Create: `backend/platform-common/common-messaging/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`

- [ ] **Step 1: Thêm `spring-boot-starter-test-classic` & `spring-kafka-test` (`scope=test`) vào `backend/platform-common/common-messaging/pom.xml`**

```xml
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
    <dependency>
      <groupId>org.springframework.kafka</groupId>
      <artifactId>spring-kafka-test</artifactId>
      <scope>test</scope>
    </dependency>
```

- [ ] **Step 2: Viết failing tests `CommonKafkaAutoConfigurationTest.java` và `IdempotentEventProcessorTest.java`**

`CommonKafkaAutoConfigurationTest.java`:
```java
package com.agriculture.common.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class CommonKafkaAutoConfigurationTest {

    @Test
    @SuppressWarnings("unchecked")
    void createsDefaultErrorHandlerWithDltRecovererAndBackoff() {
        CommonKafkaAutoConfiguration config = new CommonKafkaAutoConfiguration();
        KafkaErrorHandlingProperties properties = new KafkaErrorHandlingProperties();
        KafkaTemplate<Object, Object> template = mock(KafkaTemplate.class);

        CommonErrorHandler errorHandler = config.kafkaCommonErrorHandler(template, properties);

        assertThat(errorHandler).isInstanceOf(DefaultErrorHandler.class);
        assertThat(KafkaMessagingConstants.DLT_SUFFIX).isEqualTo(".DLT");
        assertThat(KafkaMessagingConstants.TRUSTED_PACKAGES)
                .isNotEqualTo("*")
                .contains("com.agriculture.common.core");
    }
}
```

`IdempotentEventProcessorTest.java`:
```java
package com.agriculture.common.messaging;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotentEventProcessorTest {

    @Test
    void processesEventOnceAndSkipsDuplicates() {
        Set<String> seen = ConcurrentHashMap.newKeySet();
        ProcessedEventStore store = (eventId, group) -> seen.add(group + ":" + eventId);
        IdempotentEventProcessor processor = new IdempotentEventProcessor(store);
        AtomicInteger counter = new AtomicInteger(0);

        boolean first = processor.processOnce("evt-1", "notification-group", counter::incrementAndGet);
        boolean second = processor.processOnce("evt-1", "notification-group", counter::incrementAndGet);

        assertThat(first).isTrue();
        assertThat(second).isFalse();
        assertThat(counter.get()).isEqualTo(1);
    }
}
```

- [ ] **Step 3: Chạy test xác nhận FAIL**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-messaging -am test
```
Expected: `COMPILATION ERROR`.

- [ ] **Step 4: Cài đặt các class trong `common-messaging` & `AutoConfiguration.imports`**

`KafkaMessagingConstants.java`:
```java
package com.agriculture.common.messaging;

public final class KafkaMessagingConstants {
    public static final String TRUSTED_PACKAGES =
            "com.agriculture.common.core,com.agriculture.common.messaging,com.agriculture.weather,com.agriculture.crop,com.agriculture.notification";
    public static final String DLT_SUFFIX = ".DLT";

    private KafkaMessagingConstants() {
    }
}
```

`KafkaErrorHandlingProperties.java`:
```java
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
```

`CommonKafkaAutoConfiguration.java`:
```java
package com.agriculture.common.messaging;

import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.messaging.converter.MessageConversionException;

/**
 * Configures standardized Kafka consumer retry backoff and Dead Letter Topic (DLT) publishing.
 */
@AutoConfiguration
@ConditionalOnClass(KafkaTemplate.class)
@EnableConfigurationProperties(KafkaErrorHandlingProperties.class)
public class CommonKafkaAutoConfiguration {

    @Bean
    @ConditionalOnBean(KafkaTemplate.class)
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    public CommonErrorHandler kafkaCommonErrorHandler(
            KafkaTemplate<?, ?> kafkaTemplate,
            KafkaErrorHandlingProperties properties
    ) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + KafkaMessagingConstants.DLT_SUFFIX, record.partition())
        );

        int retries = Math.max(0, properties.getMaxAttempts() - 1);
        ExponentialBackOffWithMaxRetries backOff = new ExponentialBackOffWithMaxRetries(retries);
        backOff.setInitialInterval(properties.getInitialIntervalMs());
        backOff.setMultiplier(properties.getMultiplier());
        backOff.setMaxInterval(properties.getMaxIntervalMs());

        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, backOff);
        errorHandler.addNotRetryableExceptions(
                IllegalArgumentException.class,
                DeserializationException.class,
                MessageConversionException.class
        );
        return errorHandler;
    }
}
```

`ProcessedEventStore.java`:
```java
package com.agriculture.common.messaging;

/**
 * Persistence contract for tracking consumed Kafka event IDs to guarantee idempotent handling.
 */
@FunctionalInterface
public interface ProcessedEventStore {
    boolean tryMarkProcessed(String eventId, String consumerGroup);
}
```

`IdempotentEventProcessor.java`:
```java
package com.agriculture.common.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Executes event consumer actions at most once per (consumerGroup, eventId).
 */
public class IdempotentEventProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(IdempotentEventProcessor.class);

    private final ProcessedEventStore processedEventStore;

    public IdempotentEventProcessor(ProcessedEventStore processedEventStore) {
        this.processedEventStore = processedEventStore;
    }

    public boolean processOnce(String eventId, String consumerGroup, Runnable action) {
        if (eventId == null || eventId.isBlank()) {
            action.run();
            return true;
        }
        if (!processedEventStore.tryMarkProcessed(eventId, consumerGroup)) {
            LOGGER.warn("Skipping duplicate Kafka event [eventId={}, group={}]", eventId, consumerGroup);
            return false;
        }
        action.run();
        return true;
    }
}
```

`backend/platform-common/common-messaging/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`:
```text
com.agriculture.common.messaging.CommonKafkaAutoConfiguration
```

- [ ] **Step 5: Chạy toàn bộ test suite cho `common-messaging`, toàn backend reactor và kiểm tra dependency của `api-gateway`**

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl platform-common/common-messaging -am test
```
Expected: `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -DskipTests=false verify
```
Expected: Toàn bộ 14 modules pass (`BUILD SUCCESS`).

Run (PowerShell):
```powershell
cd backend; .\mvnw.cmd -B -ntp -pl api-gateway dependency:tree -Dincludes=com.agriculture
```
Expected: `api-gateway` không kéo nhầm `common-web` hay `common-data-jpa`.

- [ ] **Step 6: Commit `common-messaging`**

```powershell
git add backend/platform-common/common-messaging
git commit -m "feat(common-messaging): add Kafka DLT backoff error handler and IdempotentEventProcessor"
```

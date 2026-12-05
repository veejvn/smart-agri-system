# Kiến trúc Bảo mật Hệ thống (Security Architecture)

**Phạm vi:** Toàn bộ tầng Backend (`api-gateway`, `discovery-service`, các microservices) và hạ tầng mạng triển khai.  
**Tài liệu liên quan:**
- [Gateway JWT Handling](../../backend/api-gateway/SECURITY.md)
- [Định hướng Kiến trúc Backend Production](../architecture/backend-production-architecture.md)

---

## 1. Mô hình Tin cậy (Trust Model A)

Hệ thống áp dụng **Trust Model A (Edge Authentication + Internal Network Isolation)**:

1. **Phòng tuyến biên giới (`api-gateway`):** Là điểm tiếp nhận traffic duy nhất từ bên ngoài, chịu trách nhiệm xác thực JWT, loại bỏ header định danh giả mạo từ client, và tiêm các header danh tính đã được xác minh (`X-User-Id`, `X-Username`, `X-Roles`) vào request nội bộ.
2. **Cô lập mạng nội bộ (`backend-net`):** Các microservice và cơ sở dữ liệu nằm trong mạng nội bộ không mở port trực tiếp ra bên ngoài, chỉ nhận lưu lượng đi qua `api-gateway` hoặc giao tiếp nội bộ giữa các service.

---

## 2. Xác thực & Kiểm soát tại API Gateway

Cơ chế kiểm soát được cài đặt trong `JwtAuthenticationGlobalFilter` (`backend/api-gateway`):

- **CORS Preflight:** Request `HTTP OPTIONS` được cho phép đi qua trực tiếp mà không yêu cầu `Authorization` header; chính sách CORS được cấu hình qua `globalcors` với biến môi trường `CORS_ALLOWED_ORIGINS`.
- **Làm sạch Header định danh (Identity Stripping):** Mọi request (kể cả public và protected) đều bị xóa các header `X-User-Id`, `X-Username`, `X-Roles` (không phân biệt hoa thường) do client gửi lên trước khi chuyển tiếp.
- **Allowlist đường dẫn công khai:** Chỉ cho phép không cần token đối với các đường dẫn chính xác:
  - `/api/auth/login`
  - `/api/auth/register`
  - `/api/auth/refresh`
  - `/error`
  - `/actuator/health` và `/actuator/health/**`
  - Endpoint `POST /api/auth/logout` **không** nằm trong allowlist công khai và bắt buộc phải có Bearer token hợp lệ.
- **Xác thực JWT & Claim bắt buộc:**
  - Ký và kiểm chứng bằng HS256 dùng chung `APP_JWT_SECRET` (Base64-decoded) giữa `api-gateway` và `auth-service` (`api-gateway` bắt buộc truyền `APP_JWT_SECRET`, không có fallback mặc định).
  - Claim `userId` (hoặc fallback `id`) là **bắt buộc** và không được rỗng; nếu thiếu hoặc token không hợp lệ, Gateway trả về `HTTP 401`.
  - Sau khi xác thực thành công, Gateway tiêm `X-User-Id`, `X-Username` (`sub`/`username`), và `X-Roles` (`roles`).
- **Chuẩn hóa phản hồi lỗi 401 (RFC 6750):**
  - Header `WWW-Authenticate: Bearer error="invalid_token"`
  - Body JSON: `{"status":401,"error":"Unauthorized","message":"Authentication is required or the token is invalid"}`
  - Ghi log cảnh báo `WARN` phục vụ giám sát.

---

## 3. Bảo mật tại `auth-service` & Các Microservices

### 3.1. `auth-service`
- `JwtUtils` phát hành JWT kèm các claim `userId` và `roles` cả khi đăng nhập và làm mới token.
- `WebSecurityConfig` chỉ `permitAll()` cho `/api/auth/login`, `/api/auth/register`, `/api/auth/refresh`, `/actuator/health`, `/actuator/health/**`, và `/error`; mọi endpoint khác (bao gồm `/api/auth/logout`) đều yêu cầu `authenticated()`.

### 3.2. Ràng buộc Header `X-User-Id` tại Microservices
- Các controller nghiệp vụ (`user-service`, `crop-service`, `forum-service`, `notification-service`) yêu cầu tường minh `@RequestHeader("X-User-Id") Long userId` (không sử dụng `required = false` hay `defaultValue = "1"`).

### 3.3. Giao tiếp liên dịch vụ qua OpenFeign (`forum-service` ↔ `user-service`)
- `FeignHeaderForwardingConfiguration` trong `forum-service` **không** chuyển tiếp `X-User-Id`, `X-Username`, `X-Roles` của người dùng gọi API sang `user-service` (tránh lỗi Confused Deputy), mà chỉ gắn header định danh dịch vụ `X-Service-Name: forum-service`.
- Truy vấn thông tin tác giả sử dụng endpoint batch `POST /api/users/profile/batch` trả về `UserProfileViewDTO` (chỉ gồm thông tin hiển thị công khai, ẩn PII nhạy cảm), kết hợp Caffeine cache (`authorProfiles`, gồm negative caching) và Resilience4j fallback.

---

## 4. Bảo mật Discovery & Cô lập Mạng

- **Eureka (`discovery-service`):** Bật Spring Security HTTP Basic Authentication qua `SecurityConfiguration` (`EUREKA_USER` / `EUREKA_PASSWORD`), tắt CSRF riêng cho `/eureka/**` để các Eureka client đăng ký và gửi heartbeat bình thường. Toàn bộ microservice sử dụng URI dạng `http://${EUREKA_USER}:${EUREKA_PASSWORD}@${EUREKA_HOST}:8761/eureka/`.
- **Docker Compose (`docker-compose.yml`):**
  - Không mở cổng `8761` của `discovery-service` ra host.
  - Mạng `backend-net` được cấu hình `internal: true` để cô lập databases, Kafka/Zookeeper, Discovery và backend services.
  - Duy nhất `api-gateway` kết nối cả `agriculture-net` và `backend-net` và mở cổng `8080`.

---

## 5. Lưu ý Tồn đọng cho Giai đoạn Production tiếp theo

Chi tiết lộ trình nâng cấp được theo dõi tại [Định hướng Kiến trúc Backend Production](../architecture/backend-production-architecture.md), bao gồm các hạng mục chính:
- Bổ sung kiểm tra quyền sở hữu (Ownership / RBAC) ở tầng Service/Web cho downstream services (`crop-service`, `notification-service`, `forum-service`) để phòng chống IDOR.
- Bổ sung Rate Limiting tại `api-gateway` (Redis Token Bucket).
- Chuẩn hóa non-root Dockerfile, tắt `show-details: always` và gỡ bỏ fallback credentials ở các service nghiệp vụ chưa kích hoạt trong Compose/CI.

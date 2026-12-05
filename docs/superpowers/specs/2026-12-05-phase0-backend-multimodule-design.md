# Design Specification: Phase 0 — Backend Maven Multi-Module & Build Alignment

**Ngày lập:** 2026-12-05  
**Dự án:** Smart Agriculture Management System  
**Module:** `backend/`, Dockerfiles, Docker Compose, GitHub Actions CI, Render Blueprint  
**Kiến trúc tổng thể:** [Backend Production Architecture](../../architecture/backend-production-architecture.md) (Mục 3 `AD-01` & Mục 5 `Phase 0`)

---

## 1. Mục tiêu & Phạm vi (Goal & Scope)

### Mục tiêu
Chuẩn hóa cấu trúc đóng gói của toàn bộ tầng Backend từ 8 dự án Maven độc lập thành một **Maven Multi-Module Reactor** (`backend/pom.xml`) kèm bộ khung thư viện dùng chung `platform-common/`, đồng thời đồng bộ hóa **Docker build context** và **CI/CD pipeline** để sẵn sàng phát triển các lớp hạ tầng/base ở Phase 1 và Phase 2 mà không làm gián đoạn luồng build/deploy hiện tại.

### Trong phạm vi (In-Scope)
* Tạo `backend/pom.xml` làm Parent/Aggregator POM quản lý tập trung phiên bản (`Java 25`, `Spring Boot 4.1.1`, `Spring Cloud 2025.1.3`, `Lombok 1.18.48`, `jjwt 0.11.5`), `<dependencyManagement>` và `<pluginManagement>`.
* Tạo aggregator `backend/platform-common/pom.xml` và 4 submodule skeleton (`common-core`, `common-web`, `common-data-jpa`, `common-messaging`) kèm marker class để reactor compile/verify sạch.
* Chuyển đổi `pom.xml` của toàn bộ 8 microservices (`discovery-service`, `api-gateway`, `auth-service`, `user-service`, `crop-service`, `weather-service`, `forum-service`, `notification-service`) sang kế thừa `backend/pom.xml`.
* Tạo `backend/.dockerignore` và cập nhật toàn bộ 8 `backend/*/Dockerfile` sang build context `./backend` (chạy non-root `spring:spring` + `curl` đồng bộ).
* Đồng bộ build context trong `docker-compose.yml`, `.github/workflows/ci.yml` và `render.yaml`.

### Ngoài phạm vi (Out-of-Scope)
* Chưa triển khai Redis, Rate Limiting, Circuit Breaker hay cấu hình route mới ở `api-gateway` (thuộc **Phase 1**).
* Chưa viết logic cho `GlobalExceptionHandler`, `GatewayIdentityFilter`, `BaseEntity`, `@Idempotent` hay Kafka `.DLT` trong `platform-common` (thuộc **Phase 2**).
* Chưa thay đổi logic nghiệp vụ, schema DB hay cấu hình `application.yml` của các microservice.

---

## 2. Thiết kế Phân tầng Maven Multi-Module

### 2.1. Cấu trúc cây thư mục mục tiêu
```text
backend/
├── pom.xml                           # Parent/Aggregator POM (packaging: pom)
├── .dockerignore                     # Loại trừ target/, .git/, IDE files khỏi context
├── platform-common/
│   ├── pom.xml                       # Aggregator POM cho shared libs (packaging: pom)
│   ├── common-core/                  # Core contracts, thuần Java/Lombok (không Web/JPA)
│   ├── common-web/                   # WebMVC, Validation, Security (chỉ cho Servlet services)
│   ├── common-data-jpa/              # JPA auditing, BaseEntity (chỉ cho SQL services)
│   └── common-messaging/             # Spring Kafka contracts & error handling
├── discovery-service/
├── api-gateway/
├── auth-service/
├── user-service/
├── crop-service/
├── weather-service/
├── forum-service/
└── notification-service/
```

### 2.2. Nguyên tắc Tách phụ thuộc (Dependency Isolation)
1. **Tương thích Reactive (`api-gateway`) vs Servlet (7 services còn lại):**
   * `api-gateway` sử dụng **Spring Cloud Gateway Server WebFlux** (Reactive). Do đó `common-core` tuyệt đối **không** kéo theo `spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa` hay Servlet API; `api-gateway` về sau chỉ được phép phụ thuộc `common-core`.
   * `common-web` chỉ phục vụ các service Servlet (`auth`, `user`, `crop`, `weather`, `forum`, `notification`).
2. **Đóng gói thư viện thuần cho `platform-common`:**
   * `spring-boot-maven-plugin` chỉ được khai báo cấu hình chung trong `<pluginManagement>` ở `backend/pom.xml` và chỉ kích hoạt trong `<build><plugins>` của 8 microservice app.
   * Các module `common-*` không kích hoạt `spring-boot-maven-plugin` để tránh lỗi Maven `Unable to find a single main class` khi chạy `mvn verify`/`package`.
3. **Loại bỏ trùng lặp ở Service `pom.xml`:**
   * Mỗi service kế thừa `com.agriculture:smart-agriculture-backend:0.0.1-SNAPSHOT` qua `<relativePath>../pom.xml</relativePath>`.
   * Xóa bỏ `<groupId>`, `<version>`, `<properties>` trùng lặp, `<dependencyManagement>` cho `spring-cloud-dependencies` và `<configuration>` lặp của `maven-compiler-plugin`.

---

## 3. Thiết kế Docker Build Context `./backend`

### 3.1. Vấn đề cần giải quyết
Hiện tại mỗi `Dockerfile` đặt context tại `./backend/<service>`. Khi các microservice phụ thuộc vào `platform-common`, build context ở cấp con không thể nhìn thấy `backend/pom.xml` và `backend/platform-common/`.

### 3.2. Chiến lược Docker Multi-Stage & Layer Caching
Tất cả 8 `Dockerfile` chuyển sang build context `./backend` với cấu trúc 2 stage:
1. **Stage `build` (`maven:3.9.15-eclipse-temurin-25-alpine`):**
   * Copy `pom.xml` gốc, `platform-common/pom.xml`, 4 file `pom.xml` của `common-*` và toàn bộ 8 file `*/pom.xml` của các service trước.
     * *Lý do:* Maven Reactor đọc danh sách `<modules>` trong `backend/pom.xml` và yêu cầu mọi `pom.xml` con phải hiện diện khi parse POM; đồng thời giữ nguyên cấu trúc POM ở layer đầu giúp tận dụng Docker cache khi chỉ sửa code Java.
   * Copy toàn bộ `platform-common/` và riêng `<service>/src` của service mục tiêu.
   * Build chọn lọc bằng reactor flags:
     ```dockerfile
     RUN mvn -B -ntp -pl <service> -am package -DskipTests
     ```
     (`-pl` chọn service mục tiêu, `-am` chỉ build thêm các module phụ thuộc nội bộ cần thiết).
2. **Stage `runtime` (`eclipse-temurin:25-jre-alpine`):**
   * Đồng bộ trên cả 8 services: cài `curl` (phục vụ healthcheck probe trong Compose/K8s), tạo user/group non-root `spring:spring`, chuyển sang `USER spring:spring`.
   * Copy artifact từ `/app/<service>/target/*.jar` vào `/app/app.jar`.

---

## 4. Đồng bộ Hạ tầng Compose, CI/CD & Render

| Thành phần | Hiện tại | Sau Phase 0 |
|---|---|---|
| **`docker-compose.yml`** | `build: context: ./backend/<service>` | `build: context: ./backend` + `dockerfile: <service>/Dockerfile` |
| **`.github/workflows/ci.yml` (`backend` job)** | `working-directory: backend/<service>`, chạy `mvn ... verify` | `working-directory: backend`, chạy `mvn -B -ntp -pl ${{ matrix.service }} -am -DskipTests=false verify` |
| **`.github/workflows/ci.yml` (`image-check`, `images`)** | `context: backend/${{ matrix.service }}` | `context: backend`, giữ `file: backend/${{ matrix.service }}/Dockerfile` |
| **`render.yaml`** | `dockerContext: ./backend/<service>` | `dockerContext: ./backend`, giữ `dockerfilePath: ./backend/<service>/Dockerfile` |

---

## 5. Rủi ro & Phương án Giảm thiểu

* **Lỗi Maven Reactor thiếu module trong Docker (`Non-readable POM`):** Đã xử lý bằng cách copy đủ 14 file `pom.xml` của reactor ở bước đầu trong mọi `Dockerfile`.
* **Trùng lặp `.jar` khi `COPY /app/<service>/target/*.jar`:** `platform-common/*` không chạy `spring-boot-maven-plugin` còn các service chỉ xuất ra 1 fat JAR (không sinh thêm `-plain.jar` trừ khi cấu hình classifier khác). Cần xác minh bằng lệnh `docker build` thực tế.
* **Lệnh CI thay đổi đường dẫn tương đối:** Khi `working-directory` đổi sang `backend`, mọi tham số `-pl <service>` phải khớp chính xác tên thư mục trong `<modules>` của `backend/pom.xml`.

---

## 6. Tiêu chí Nghiệm thu (Acceptance Criteria)

1. `cd backend; mvn -B -ntp -DskipTests=false verify` chạy thành công toàn bộ 14 modules (gồm `smart-agriculture-backend`, `platform-common`, 4 `common-*`, và 8 services), không có test nào bị bỏ qua hoặc lỗi.
2. `cd backend; mvn -B -ntp -pl api-gateway -am -DskipTests=false verify` mô phỏng đúng job CI thành công.
3. `docker compose config --quiet` thoát mã `0`.
4. `docker build -f backend/api-gateway/Dockerfile -t local/api-gateway:phase0-test backend` build thành công với runtime user `spring:spring`.

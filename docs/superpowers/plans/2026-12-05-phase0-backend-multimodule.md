# Phase 0: Backend Maven Multi-Module & Platform Common Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Chuyển `backend/` từ 8 dự án Maven rời rạc sang kiến trúc Maven Multi-Module với `backend/pom.xml` làm Parent POM, dựng khung thư viện dùng chung `backend/platform-common/` (`common-core`, `common-web`, `common-data-jpa`, `common-messaging`) và cập nhật đồng bộ Docker build context, Compose, CI/CD, Render mà không làm gãy bất kỳ pipeline hay test nào hiện có.

**Architecture:** Thiết lập `backend/pom.xml` kế thừa `spring-boot-starter-parent:4.1.1` để quản lý tập trung phiên bản (`Java 25`, `Spring Cloud 2025.1.3`, `Lombok 1.18.48`, `jjwt 0.11.5`), plugin và BOM cho toàn bộ 8 microservice cùng 4 module thư viện dưới `platform-common`. Toàn bộ `Dockerfile` chuyển sang build context `./backend` sử dụng lệnh `mvn -B -ntp -pl <service> -am package -DskipTests` để Docker layer cache tối ưu và giữ nguyên tính độc lập khi đóng gói từng container.

**Tech Stack:** Java 25, Spring Boot 4.1.1, Spring Cloud 2025.1.3, Maven Multi-Module, Docker (Eclipse Temurin 25 Alpine), GitHub Actions, Docker Compose, Render Blueprint.

**Spec Reference:** [Phase 0 Design Specification](../specs/2026-12-05-phase0-backend-multimodule-design.md) & [Backend Production Architecture](../../architecture/backend-production-architecture.md) (Mục 3 `AD-01` và Mục 5 `Phase 0`).

---

## File Structure

### Files to Create
- `backend/pom.xml`: Parent/Aggregator POM cho toàn bộ backend, quản lý `<modules>`, `<dependencyManagement>` và `<pluginManagement>`.
- `backend/platform-common/pom.xml`: Aggregator POM cho 4 thư viện dùng chung.
- `backend/platform-common/common-core/pom.xml`: Thư viện lõi không kéo Servlet/JPA (tương thích cả WebFlux `api-gateway`).
- `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/CommonCoreMarker.java`: Marker class để Maven compile và module verification hoạt động sạch.
- `backend/platform-common/common-web/pom.xml`: Thư viện nền cho Servlet MVC services (Validation, Security, WebMVC).
- `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/CommonWebMarker.java`: Marker class cho `common-web`.
- `backend/platform-common/common-data-jpa/pom.xml`: Thư viện nền cho JPA services.
- `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/CommonDataJpaMarker.java`: Marker class cho `common-data-jpa`.
- `backend/platform-common/common-messaging/pom.xml`: Thư viện nền cho Kafka Producer/Consumer.
- `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/CommonMessagingMarker.java`: Marker class cho `common-messaging`.
- `backend/.dockerignore`: Loại trừ `target/`, `.git/`, IDE files khỏi Docker build context `./backend`.

### Files to Modify
- `backend/discovery-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/api-gateway/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/auth-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/user-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/crop-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/weather-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/forum-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/notification-service/pom.xml`: Đổi parent sang `smart-agriculture-backend`, xóa khai báo lặp.
- `backend/discovery-service/Dockerfile`: Cập nhật multi-module build với context `./backend`.
- `backend/api-gateway/Dockerfile`: Cập nhật multi-module build với context `./backend`.
- `backend/auth-service/Dockerfile`: Cập nhật multi-module build với context `./backend`.
- `backend/user-service/Dockerfile`: Cập nhật multi-module build với context `./backend`.
- `backend/crop-service/Dockerfile`: Cập nhật multi-module build với context `./backend`, non-root `spring:spring` + `curl`.
- `backend/weather-service/Dockerfile`: Cập nhật multi-module build với context `./backend`, non-root `spring:spring` + `curl`.
- `backend/forum-service/Dockerfile`: Cập nhật multi-module build với context `./backend`, non-root `spring:spring` + `curl`.
- `backend/notification-service/Dockerfile`: Cập nhật multi-module build với context `./backend`, non-root `spring:spring` + `curl`.
- `docker-compose.yml`: Đổi `build.context` sang `./backend` và chỉ định `dockerfile: <service>/Dockerfile`.
- `.github/workflows/ci.yml`: Chạy Maven từ `backend/` với `-pl ${{ matrix.service }} -am`; đổi Docker `context: backend` cho `image-check` và `images`.
- `render.yaml`: Đổi `dockerContext` sang `./backend` cho cả 4 services.

---

### Task 1: Tạo Parent POM (`backend/pom.xml`) và Aggregator (`backend/platform-common/pom.xml`)

**Files:**
- Create: `backend/pom.xml`
- Create: `backend/platform-common/pom.xml`

- [ ] **Step 1: Tạo `backend/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.1</version>
    <relativePath/>
  </parent>

  <groupId>com.agriculture</groupId>
  <artifactId>smart-agriculture-backend</artifactId>
  <version>0.0.1-SNAPSHOT</version>
  <packaging>pom</packaging>

  <name>smart-agriculture-backend</name>
  <description>Parent POM for Smart Agriculture Microservices Platform</description>

  <modules>
    <module>platform-common</module>
    <module>discovery-service</module>
    <module>api-gateway</module>
    <module>auth-service</module>
    <module>user-service</module>
    <module>crop-service</module>
    <module>weather-service</module>
    <module>forum-service</module>
    <module>notification-service</module>
  </modules>

  <properties>
    <java.version>25</java.version>
    <spring-cloud.version>2025.1.3</spring-cloud.version>
    <lombok.version>1.18.48</lombok.version>
    <jjwt.version>0.11.5</jjwt.version>
  </properties>

  <dependencyManagement>
    <dependencies>
      <dependency>
        <groupId>org.springframework.cloud</groupId>
        <artifactId>spring-cloud-dependencies</artifactId>
        <version>${spring-cloud.version}</version>
        <type>pom</type>
        <scope>import</scope>
      </dependency>

      <dependency>
        <groupId>com.agriculture</groupId>
        <artifactId>common-core</artifactId>
        <version>${project.version}</version>
      </dependency>
      <dependency>
        <groupId>com.agriculture</groupId>
        <artifactId>common-web</artifactId>
        <version>${project.version}</version>
      </dependency>
      <dependency>
        <groupId>com.agriculture</groupId>
        <artifactId>common-data-jpa</artifactId>
        <version>${project.version}</version>
      </dependency>
      <dependency>
        <groupId>com.agriculture</groupId>
        <artifactId>common-messaging</artifactId>
        <version>${project.version}</version>
      </dependency>
    </dependencies>
  </dependencyManagement>

  <build>
    <pluginManagement>
      <plugins>
        <plugin>
          <groupId>org.apache.maven.plugins</groupId>
          <artifactId>maven-compiler-plugin</artifactId>
          <configuration>
            <annotationProcessorPaths>
              <path>
                <groupId>org.projectlombok</groupId>
                <artifactId>lombok</artifactId>
                <version>${lombok.version}</version>
              </path>
            </annotationProcessorPaths>
          </configuration>
        </plugin>
        <plugin>
          <groupId>org.springframework.boot</groupId>
          <artifactId>spring-boot-maven-plugin</artifactId>
          <configuration>
            <excludes>
              <exclude>
                <groupId>org.projectlombok</groupId>
                <artifactId>lombok</artifactId>
              </exclude>
            </excludes>
          </configuration>
        </plugin>
      </plugins>
    </pluginManagement>
  </build>
</project>
```

- [ ] **Step 2: Tạo `backend/platform-common/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>

  <artifactId>platform-common</artifactId>
  <packaging>pom</packaging>

  <name>platform-common</name>
  <description>Shared Platform Libraries Aggregator</description>

  <modules>
    <module>common-core</module>
    <module>common-web</module>
    <module>common-data-jpa</module>
    <module>common-messaging</module>
  </modules>
</project>
```

---

### Task 2: Tạo 4 Module Skeleton dưới `backend/platform-common/`

**Files:**
- Create: `backend/platform-common/common-core/pom.xml`
- Create: `backend/platform-common/common-core/src/main/java/com/agriculture/common/core/CommonCoreMarker.java`
- Create: `backend/platform-common/common-web/pom.xml`
- Create: `backend/platform-common/common-web/src/main/java/com/agriculture/common/web/CommonWebMarker.java`
- Create: `backend/platform-common/common-data-jpa/pom.xml`
- Create: `backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/CommonDataJpaMarker.java`
- Create: `backend/platform-common/common-messaging/pom.xml`
- Create: `backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/CommonMessagingMarker.java`

- [ ] **Step 1: Tạo `common-core` POM và marker class**

`backend/platform-common/common-core/pom.xml`:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>platform-common</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>

  <artifactId>common-core</artifactId>
  <name>common-core</name>
  <description>Core shared contracts, DTOs and exceptions (framework-agnostic)</description>

  <dependencies>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
  </dependencies>
</project>
```

`backend/platform-common/common-core/src/main/java/com/agriculture/common/core/CommonCoreMarker.java`:
```java
package com.agriculture.common.core;

/**
 * Marker interface for the common-core shared module.
 */
public final class CommonCoreMarker {
    private CommonCoreMarker() {
    }
}
```

- [ ] **Step 2: Tạo `common-web` POM và marker class**

`backend/platform-common/common-web/pom.xml`:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>platform-common</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>

  <artifactId>common-web</artifactId>
  <name>common-web</name>
  <description>Shared WebMVC error handling, security context filter and idempotency support</description>

  <dependencies>
    <dependency>
      <groupId>com.agriculture</groupId>
      <artifactId>common-core</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-validation</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-security</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
  </dependencies>
</project>
```

`backend/platform-common/common-web/src/main/java/com/agriculture/common/web/CommonWebMarker.java`:
```java
package com.agriculture.common.web;

/**
 * Marker class for the common-web shared module.
 */
public final class CommonWebMarker {
    private CommonWebMarker() {
    }
}
```

- [ ] **Step 3: Tạo `common-data-jpa` POM và marker class**

`backend/platform-common/common-data-jpa/pom.xml`:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>platform-common</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>

  <artifactId>common-data-jpa</artifactId>
  <name>common-data-jpa</name>
  <description>Shared JPA BaseEntity with optimistic locking and auditing</description>

  <dependencies>
    <dependency>
      <groupId>com.agriculture</groupId>
      <artifactId>common-core</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
  </dependencies>
</project>
```

`backend/platform-common/common-data-jpa/src/main/java/com/agriculture/common/data/jpa/CommonDataJpaMarker.java`:
```java
package com.agriculture.common.data.jpa;

/**
 * Marker class for the common-data-jpa shared module.
 */
public final class CommonDataJpaMarker {
    private CommonDataJpaMarker() {
    }
}
```

- [ ] **Step 4: Tạo `common-messaging` POM và marker class**

`backend/platform-common/common-messaging/pom.xml`:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>platform-common</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>

  <artifactId>common-messaging</artifactId>
  <name>common-messaging</name>
  <description>Shared Kafka messaging contracts, error handling and DLT support</description>

  <dependencies>
    <dependency>
      <groupId>com.agriculture</groupId>
      <artifactId>common-core</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.kafka</groupId>
      <artifactId>spring-kafka</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
  </dependencies>
</project>
```

`backend/platform-common/common-messaging/src/main/java/com/agriculture/common/messaging/CommonMessagingMarker.java`:
```java
package com.agriculture.common.messaging;

/**
 * Marker class for the common-messaging shared module.
 */
public final class CommonMessagingMarker {
    private CommonMessagingMarker() {
    }
}
```

- [ ] **Step 5: Kiểm tra build riêng `platform-common` (không chạy các service chưa sửa)**

Run (PowerShell):
```powershell
cd backend; mvn -B -ntp -pl platform-common -am test-compile
```
Expected: `BUILD SUCCESS` cho `smart-agriculture-backend`, `platform-common`, `common-core`, `common-web`, `common-data-jpa`, `common-messaging`.

---

### Task 3: Chuyển đổi `pom.xml` của 4 Service Nền tảng (`discovery-service`, `api-gateway`, `auth-service`, `user-service`)

**Files:**
- Modify: `backend/discovery-service/pom.xml`
- Modify: `backend/api-gateway/pom.xml`
- Modify: `backend/auth-service/pom.xml`
- Modify: `backend/user-service/pom.xml`

- [ ] **Step 1: Cập nhật `backend/discovery-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>discovery-service</artifactId>
  <name>discovery-service</name>
  <description>Eureka Service Registry for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-server</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-security</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 2: Cập nhật `backend/api-gateway/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>api-gateway</artifactId>
  <name>api-gateway</name>
  <description>API Gateway for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>io.jsonwebtoken</groupId>
      <artifactId>jjwt-api</artifactId>
      <version>${jjwt.version}</version>
    </dependency>
    <dependency>
      <groupId>io.jsonwebtoken</groupId>
      <artifactId>jjwt-impl</artifactId>
      <version>${jjwt.version}</version>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>io.jsonwebtoken</groupId>
      <artifactId>jjwt-jackson</artifactId>
      <version>${jjwt.version}</version>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-gateway-server-webflux</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 3: Cập nhật `backend/auth-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>auth-service</artifactId>
  <name>auth-service</name>
  <description>Authentication Service for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-security</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-validation</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.postgresql</groupId>
      <artifactId>postgresql</artifactId>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-jackson2</artifactId>
    </dependency>
    <dependency>
      <groupId>io.jsonwebtoken</groupId>
      <artifactId>jjwt-api</artifactId>
      <version>${jjwt.version}</version>
    </dependency>
    <dependency>
      <groupId>io.jsonwebtoken</groupId>
      <artifactId>jjwt-impl</artifactId>
      <version>${jjwt.version}</version>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>io.jsonwebtoken</groupId>
      <artifactId>jjwt-jackson</artifactId>
      <version>${jjwt.version}</version>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-security-test</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 4: Cập nhật `backend/user-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>user-service</artifactId>
  <name>user-service</name>
  <description>User Service for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.postgresql</groupId>
      <artifactId>postgresql</artifactId>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-openfeign</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc-test</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 5: Chạy Maven verify cho cụm 4 service nền tảng**

Run (PowerShell):
```powershell
cd backend; mvn -B -ntp -pl discovery-service,api-gateway,auth-service,user-service -am -DskipTests=false verify
```
Expected: `BUILD SUCCESS`, tất cả test của `api-gateway`, `auth-service`, `user-service` đều pass.

---

### Task 4: Chuyển đổi `pom.xml` của 4 Service Nghiệp vụ (`crop-service`, `weather-service`, `forum-service`, `notification-service`)

**Files:**
- Modify: `backend/crop-service/pom.xml`
- Modify: `backend/weather-service/pom.xml`
- Modify: `backend/forum-service/pom.xml`
- Modify: `backend/notification-service/pom.xml`

- [ ] **Step 1: Cập nhật `backend/crop-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>crop-service</artifactId>
  <name>crop-service</name>
  <description>Crop Management Service for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.postgresql</groupId>
      <artifactId>postgresql</artifactId>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc-test</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 2: Cập nhật `backend/weather-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>weather-service</artifactId>
  <name>weather-service</name>
  <description>Weather Service for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-mongodb</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.kafka</groupId>
      <artifactId>spring-kafka</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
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
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 3: Cập nhật `backend/forum-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>forum-service</artifactId>
  <name>forum-service</name>
  <description>Community Forum Service for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-mongodb</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-openfeign</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-circuitbreaker-resilience4j</artifactId>
    </dependency>
    <dependency>
      <groupId>com.github.ben-manes.caffeine</groupId>
      <artifactId>caffeine</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-test-classic</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 4: Cập nhật `backend/notification-service/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
  xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <parent>
    <groupId>com.agriculture</groupId>
    <artifactId>smart-agriculture-backend</artifactId>
    <version>0.0.1-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>
  </parent>
  <artifactId>notification-service</artifactId>
  <name>notification-service</name>
  <description>Notification Service for Smart Agriculture</description>

  <dependencies>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-data-jpa</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.cloud</groupId>
      <artifactId>spring-cloud-starter-netflix-eureka-client</artifactId>
    </dependency>
    <dependency>
      <groupId>org.postgresql</groupId>
      <artifactId>postgresql</artifactId>
      <scope>runtime</scope>
    </dependency>
    <dependency>
      <groupId>org.springframework.kafka</groupId>
      <artifactId>spring-kafka</artifactId>
    </dependency>
    <dependency>
      <groupId>org.projectlombok</groupId>
      <artifactId>lombok</artifactId>
      <version>${lombok.version}</version>
      <optional>true</optional>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-actuator</artifactId>
    </dependency>
    <dependency>
      <groupId>io.micrometer</groupId>
      <artifactId>micrometer-tracing-bridge-brave</artifactId>
    </dependency>
    <dependency>
      <groupId>org.springframework.boot</groupId>
      <artifactId>spring-boot-starter-webmvc-test</artifactId>
      <scope>test</scope>
    </dependency>
  </dependencies>

  <build>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-compiler-plugin</artifactId>
      </plugin>
      <plugin>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-maven-plugin</artifactId>
      </plugin>
    </plugins>
  </build>
</project>
```

- [ ] **Step 5: Chạy `mvn verify` toàn bộ Reactor (14 modules)**

Run (PowerShell):
```powershell
cd backend; mvn -B -ntp -DskipTests=false verify
```
Expected: `BUILD SUCCESS` cho tất cả 14 modules (`smart-agriculture-backend`, `platform-common`, `common-core`, `common-web`, `common-data-jpa`, `common-messaging`, và 8 services).

- [ ] **Step 6: Commit Maven Multi-Module setup**

```powershell
git add backend/pom.xml backend/platform-common backend/*/pom.xml
git commit -m "build(backend): convert to maven multi-module with platform-common skeleton"
```

---

### Task 5: Tạo `backend/.dockerignore` và Cập nhật Toàn bộ 8 `Dockerfile` sang Build Context `./backend`

**Files:**
- Create: `backend/.dockerignore`
- Modify: `backend/discovery-service/Dockerfile`
- Modify: `backend/api-gateway/Dockerfile`
- Modify: `backend/auth-service/Dockerfile`
- Modify: `backend/user-service/Dockerfile`
- Modify: `backend/crop-service/Dockerfile`
- Modify: `backend/weather-service/Dockerfile`
- Modify: `backend/forum-service/Dockerfile`
- Modify: `backend/notification-service/Dockerfile`

- [ ] **Step 1: Tạo `backend/.dockerignore`**

```dockerignore
**/target/
.git/
*.md
.idea/
.vscode/
```

- [ ] **Step 2: Cập nhật `backend/discovery-service/Dockerfile`**

```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY discovery-service/src ./discovery-service/src
RUN mvn -B -ntp -pl discovery-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/discovery-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8761
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- [ ] **Step 3: Cập nhật `backend/api-gateway/Dockerfile`**

```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY api-gateway/src ./api-gateway/src
RUN mvn -B -ntp -pl api-gateway -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/api-gateway/target/*.jar app.jar
USER spring:spring
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- [ ] **Step 4: Cập nhật `backend/auth-service/Dockerfile`**

```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY auth-service/src ./auth-service/src
RUN mvn -B -ntp -pl auth-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/auth-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- [ ] **Step 5: Cập nhật `backend/user-service/Dockerfile`**

```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY user-service/src ./user-service/src
RUN mvn -B -ntp -pl user-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/user-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- [ ] **Step 6: Cập nhật `backend/crop-service/Dockerfile`, `weather-service/Dockerfile`, `forum-service/Dockerfile`, `notification-service/Dockerfile`**

`backend/crop-service/Dockerfile`:
```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY crop-service/src ./crop-service/src
RUN mvn -B -ntp -pl crop-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/crop-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`backend/weather-service/Dockerfile`:
```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY weather-service/src ./weather-service/src
RUN mvn -B -ntp -pl weather-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/weather-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`backend/forum-service/Dockerfile`:
```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY forum-service/src ./forum-service/src
RUN mvn -B -ntp -pl forum-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/forum-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8085
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`backend/notification-service/Dockerfile`:
```dockerfile
FROM maven:3.9.15-eclipse-temurin-25-alpine AS build
WORKDIR /app
COPY pom.xml ./
COPY platform-common/pom.xml ./platform-common/
COPY platform-common/common-core/pom.xml ./platform-common/common-core/
COPY platform-common/common-web/pom.xml ./platform-common/common-web/
COPY platform-common/common-data-jpa/pom.xml ./platform-common/common-data-jpa/
COPY platform-common/common-messaging/pom.xml ./platform-common/common-messaging/
COPY discovery-service/pom.xml ./discovery-service/
COPY api-gateway/pom.xml ./api-gateway/
COPY auth-service/pom.xml ./auth-service/
COPY user-service/pom.xml ./user-service/
COPY crop-service/pom.xml ./crop-service/
COPY weather-service/pom.xml ./weather-service/
COPY forum-service/pom.xml ./forum-service/
COPY notification-service/pom.xml ./notification-service/

COPY platform-common/ ./platform-common/
COPY notification-service/src ./notification-service/src
RUN mvn -B -ntp -pl notification-service -am package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl && addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/notification-service/target/*.jar app.jar
USER spring:spring
EXPOSE 8086
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- [ ] **Step 7: Commit Dockerfiles & `.dockerignore`**

```powershell
git add backend/.dockerignore backend/*/Dockerfile
git commit -m "build(docker): switch backend Dockerfiles to multi-module context with non-root runtime"
```

---

### Task 6: Cập nhật `docker-compose.yml`, `.github/workflows/ci.yml` và `render.yaml`

**Files:**
- Modify: `docker-compose.yml:92-150`
- Modify: `.github/workflows/ci.yml:43-45,112-115,169-172`
- Modify: `render.yaml:9-10,50-51,70-71,121-122`

- [ ] **Step 1: Cập nhật `docker-compose.yml` cho 4 active services**

Thay thế phần `build:` của `discovery-service`, `api-gateway`, `auth-service`, `user-service` trong `docker-compose.yml`:
```yaml
  discovery-service:
    build:
      context: ./backend
      dockerfile: discovery-service/Dockerfile
...
  api-gateway:
    build:
      context: ./backend
      dockerfile: api-gateway/Dockerfile
...
  auth-service:
    build:
      context: ./backend
      dockerfile: auth-service/Dockerfile
...
  user-service:
    build:
      context: ./backend
      dockerfile: user-service/Dockerfile
```

- [ ] **Step 2: Cập nhật `.github/workflows/ci.yml`**

Cập nhật 3 chỗ trong `.github/workflows/ci.yml`:
1. Trong job `backend` (dòng 43–45):
```yaml
      - name: Build and test ${{ matrix.service }}
        working-directory: backend
        run: mvn -B -ntp -pl ${{ matrix.service }} -am -DskipTests=false verify
```
2. Trong job `image-check` (dòng 112–115):
```yaml
        with:
          context: backend
          file: backend/${{ matrix.service }}/Dockerfile
```
3. Trong job `images` (dòng 169–172):
```yaml
        with:
          context: backend
          file: backend/${{ matrix.service }}/Dockerfile
```

- [ ] **Step 3: Cập nhật `render.yaml`**

Đổi `dockerContext` ở cả 4 services trong `render.yaml`:
- `smart-agri-api-gateway`: `dockerContext: ./backend` (giữ `dockerfilePath: ./backend/api-gateway/Dockerfile`)
- `smart-agri-discovery`: `dockerContext: ./backend` (giữ `dockerfilePath: ./backend/discovery-service/Dockerfile`)
- `smart-agri-auth`: `dockerContext: ./backend` (giữ `dockerfilePath: ./backend/auth-service/Dockerfile`)
- `smart-agri-user`: `dockerContext: ./backend` (giữ `dockerfilePath: ./backend/user-service/Dockerfile`)

- [ ] **Step 4: Chạy kiểm chứng cuối Phase 0**

Run (PowerShell):
```powershell
docker compose config --quiet
```
Expected: Thoát mã `0`, không có lỗi cú pháp.

Run (PowerShell):
```powershell
docker build -f backend/api-gateway/Dockerfile -t local/api-gateway:phase0-test backend
```
Expected: Docker image build thành công từ stage `build` sang runtime non-root `spring:spring`.

Run (PowerShell):
```powershell
cd backend; mvn -B -ntp -pl api-gateway -am -DskipTests=false verify
```
Expected: `BUILD SUCCESS`, toàn bộ `JwtAuthenticationGlobalFilterTest` pass.

- [ ] **Step 5: Commit Infrastructure & CI alignment**

```powershell
git add docker-compose.yml .github/workflows/ci.yml render.yaml
git commit -m "ops(ci): align compose, GitHub Actions and Render with backend multi-module context"
```

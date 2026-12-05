# Tài liệu Hệ thống (Smart Agriculture System Docs)

Chỉ mục tập trung cho toàn bộ tài liệu kiến trúc, bảo mật, triển khai và lưu trữ lịch sử của dự án.

---

## 1. Tài liệu Đang hiệu lực (Living Documentation)

- **Kiến trúc & Lộ trình Backend:**
  - [Định hướng Kiến trúc Backend theo hướng Production](./architecture/backend-production-architecture.md) — Chiến lược Base-First, Blueprint-Driven cho 10 trụ cột kỹ thuật và lộ trình Phase 0–5.
- **Bảo mật:**
  - [Kiến trúc Bảo mật Hệ thống](./security/SECURITY_ARCHITECTURE.md) — Tổng quan Trust Model A, lọc JWT tại API Gateway, xác thực Eureka và cô lập mạng nội bộ.
  - [Gateway JWT Handling](../backend/api-gateway/SECURITY.md) — Đặc tả chi tiết bộ lọc `JwtAuthenticationGlobalFilter` tại `api-gateway`.

---

## 2. Tài liệu Triển khai & Vận hành (Nằm tại `deploy/`)

- [Tổng quan Triển khai & Kubernetes (Kustomize)](../deploy/README.md)
- [Docker Compose Production](../deploy/compose/README.md)
- [CI/CD & Rollout/Rollback trên VPS](../deploy/ci-cd/README.md)
- [Triển khai trên Render (Blueprint)](../deploy/render/README.md)

---

## 3. Lưu trữ Lịch sử (`docs/archive/`)

Các đặc tả và kế hoạch đã hoàn tất triển khai:
- [Frontend API Integration Design](./archive/plans-completed/2026-08-11-frontend-api-integration-design.md)
- [Frontend API Integration Plan](./archive/plans-completed/2026-08-11-frontend-api-integration.md)
- [VPS CI/CD Implementation Plan](./archive/plans-completed/2026-10-18-vps-cicd.md)
- [Render Deployment Implementation Plan](./archive/plans-completed/2026-10-18-render-deployment.md)

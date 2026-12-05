# Gateway JWT handling

The API gateway enforces edge JWT authentication via `JwtAuthenticationGlobalFilter` (`Ordered.HIGHEST_PRECEDENCE`). It validates the JWT signature and expiration using the same Base64-decoded HS256 `app.jwt.secret` (`APP_JWT_SECRET`) as `auth-service`.

## Request Processing Order

1. **CORS Preflight Bypass:** HTTP `OPTIONS` requests pass directly through the filter without JWT validation.
2. **Client Identity Sanitization:** Before routing any request (public or protected), the gateway strips client-supplied `X-User-Id`, `X-Username`, and `X-Roles` headers (case-insensitively).
3. **Public Path Allowlist:** Only exact public routes bypass token verification:
   - `/api/auth/login`
   - `/api/auth/register`
   - `/api/auth/refresh`
   - `/error`
   - `/actuator/health` and `/actuator/health/**`

   > **Note:** `/api/auth/logout` is **not** public and requires a valid Bearer token.
4. **Bearer Token Verification:** Protected routes require `Authorization: Bearer <JWT>`. A missing, malformed, invalid, or expired token receives HTTP `401 Unauthorized` with:
   - Header: `WWW-Authenticate: Bearer error="invalid_token"`
   - `Content-Type: application/json`
   - Body: `{"status":401,"error":"Unauthorized","message":"Authentication is required or the token is invalid"}`
   - Warning log entry in `JwtAuthenticationGlobalFilter`.
5. **Required Claims & Identity Header Injection:** The `userId` claim (with `id` as a compatibility fallback) is mandatory and must be non-blank; otherwise the gateway rejects the request with HTTP `401`. For valid tokens, it sets:
   - `X-User-Id`: `userId` claim (fallback `id`)
   - `X-Username`: `sub` claim (fallback `username` when non-blank String)
   - `X-Roles`: `roles` claim, serialized as comma-separated values when it is a `Collection`

## Configuration Requirements

- `APP_JWT_SECRET` is **required** in `api-gateway` (no default value in `application.yml`) and must match `auth-service` (`app.jwt.secret`, Base64-encoded HS256 secret).
- `CORS_ALLOWED_ORIGINS` configures `spring.cloud.gateway.server.webflux.globalcors`.

For the system-wide security model and downstream trust boundaries, see [`docs/security/SECURITY_ARCHITECTURE.md`](../../docs/security/SECURITY_ARCHITECTURE.md).

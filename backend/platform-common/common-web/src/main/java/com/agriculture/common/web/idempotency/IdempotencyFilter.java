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

package com.agriculture.common.web.idempotency;

public record IdempotencyRecord(
        IdempotencyStatus status,
        String requestHash,
        int httpStatus,
        String contentType,
        String responseBodyBase64
) {
}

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

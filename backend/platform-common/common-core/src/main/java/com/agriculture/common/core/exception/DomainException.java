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

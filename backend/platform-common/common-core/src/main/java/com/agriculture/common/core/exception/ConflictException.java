package com.agriculture.common.core.exception;

public class ConflictException extends DomainException {
    public ConflictException(String message) {
        super(409, "CONFLICT", message);
    }

    public ConflictException(String errorCode, String message) {
        super(409, errorCode, message);
    }
}

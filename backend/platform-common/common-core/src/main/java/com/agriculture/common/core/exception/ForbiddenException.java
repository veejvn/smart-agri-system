package com.agriculture.common.core.exception;

public class ForbiddenException extends DomainException {
    public ForbiddenException(String message) {
        super(403, "FORBIDDEN", message);
    }
}

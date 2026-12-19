package com.agriculture.common.core.exception;

public class BusinessValidationException extends DomainException {
    public BusinessValidationException(String message) {
        super(400, "VALIDATION_ERROR", message);
    }

    public BusinessValidationException(String errorCode, String message) {
        super(400, errorCode, message);
    }
}

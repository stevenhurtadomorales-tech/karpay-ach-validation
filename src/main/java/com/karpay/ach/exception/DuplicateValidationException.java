package com.karpay.ach.exception;

public class DuplicateValidationException extends RuntimeException {
    private final Long existingValidationId;

    public DuplicateValidationException(String message, Long existingValidationId) {
        super(message);
        this.existingValidationId = existingValidationId;
    }

    public Long getExistingValidationId() {
        return existingValidationId;
    }
}

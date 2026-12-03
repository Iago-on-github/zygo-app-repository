package com.travel_system.backend_app.exceptions;

public class RecoveryRateLimitedException extends RuntimeException {

    private final Long retryAfter;

    public RecoveryRateLimitedException(String message, Long retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }

    public Long getRetryAfter() {
        return retryAfter;
    }
}

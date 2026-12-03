package com.travel_system.backend_app.exceptions;

public class InvalidRecoveryCodeException extends RuntimeException {
    public InvalidRecoveryCodeException(String message) {
        super(message);
    }
}

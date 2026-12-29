package com.travel_system.backend_app.model.enums;

// representa o motivo do token ter sido revogado

public enum TokenRevokedReason {
    LOGOUT,
    NEW_LOGIN,
    REUSE_DETECTED,
    PASSWORD_CHANGED,
    ACCOUNT_ANONYMIZED,
    CUSTOMER_DEACTIVATE,
    CUSTOMER_LEAVE
}

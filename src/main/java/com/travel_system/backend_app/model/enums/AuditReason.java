package com.travel_system.backend_app.model.enums;

// usado para armazenar a razão da ação no fluxo de audit

public enum AuditReason {
    INACTIVITY,
    USER_REQUEST // user pedindo para excluir a própria conta

}

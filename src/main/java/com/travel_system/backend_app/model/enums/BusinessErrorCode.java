package com.travel_system.backend_app.model.enums;

/*
* atua como uma rede genércia de execeptions de regras de negócio
* */

import org.springframework.http.HttpStatus;

public enum BusinessErrorCode {

    DRIVER_HAS_SCHEDULED_TRAVEL(HttpStatus.CONFLICT, "Você possui uma viagem agendada."),
    OLD_PASSWORD_ACCOUNT_HAS_NEW_PASSWORD(HttpStatus.BAD_REQUEST, "A nova senha não pode ser igual a senha antiga."),
    PASSWORDS_MISMATCH(HttpStatus.BAD_REQUEST, "As senhas não são iguais.");

    private final HttpStatus httpStatus;
    private final String message;

    BusinessErrorCode(HttpStatus httpStatus, String details) {
        this.httpStatus = httpStatus;
        this.message = details;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }
}

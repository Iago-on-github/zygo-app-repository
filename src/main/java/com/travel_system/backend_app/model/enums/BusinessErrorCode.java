package com.travel_system.backend_app.model.enums;

/*
* atua como uma rede genércia de execeptions de regras de negócio
* */

import org.springframework.http.HttpStatus;

public enum BusinessErrorCode {

    DRIVER_HAS_SCHEDULED_TRAVEL(HttpStatus.CONFLICT, "Motorista possui uma viagem agendada, não é possível prosseguir."),
    OLD_PASSWORD_ACCOUNT_HAS_NEW_PASSWORD(HttpStatus.BAD_REQUEST, "A nova senha não pode ser igual a senha antiga."),
    PASSWORDS_MISMATCH(HttpStatus.BAD_REQUEST, "As senhas não são iguais."),
    STUDENT_WITHOUT_RESPONSIBLE(HttpStatus.BAD_REQUEST, "Você não possui nenhum responsável vinculado"),
    ENTITY_HAS_NO_BIRTHDATE(HttpStatus.BAD_REQUEST, "Você não possui data de nascimento definida, não é possível prosseguir"),
    DRIVER_HAS_TRIP_IN_PROGRESS(HttpStatus.CONFLICT, "Motorista possui uma viagem em andamento, não é possível prosseguir.");


    private final HttpStatus httpStatus;
    private final String message;

    BusinessErrorCode(HttpStatus httpStatus, String message) {
        this.httpStatus = httpStatus;
        this.message = message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getMessage() {
        return message;
    }
}

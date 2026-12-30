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
    DRIVER_HAS_TRIP_IN_PROGRESS(HttpStatus.CONFLICT, "Motorista possui uma viagem em andamento, não é possível prosseguir."),
    RESOURCE_ALREADY_LINKED(HttpStatus.CONFLICT, "Este componente já está vinculado ao componente informado da requisição."),
    RESOURCE_LINK_LIMIT_REACHED(HttpStatus.CONFLICT, "Este recurso já atingiu o limite de vínculos permitidos e não pode receber um novo vínculo."),
    DUPLICATE_CUSTOMER_PLAN(HttpStatus.CONFLICT, "O Customer já possui o plano informado. Para prosseguir, selecione um plano diferente do atual."),
    PLAN_DOWNGRADE_NOT_ALLOWED(HttpStatus.CONFLICT, "O plano requisitado é menor do que o plano atual."),
    CUSTOMER_DEACTIVATED(HttpStatus.CONFLICT, "O Customer no qual você fazia parte foi desativado. Para mais informaçoes, entre em contato.");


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

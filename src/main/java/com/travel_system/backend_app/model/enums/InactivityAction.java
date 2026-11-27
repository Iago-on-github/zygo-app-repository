package com.travel_system.backend_app.model.enums;

/*
* representa a ação calcualda a partir da situação da conta atualmente e da data atual
*
* a "data atual" é importante por conta dos lembretes de aviso prévio, o sistema não faz ações de remoção sem avisos prévios
*
* os dados dos dias são controlados pelas contantes em Policy, sempre verificar seus valores para basear-se aqui
* */

public enum InactivityAction {
    NONE,

    WARN_INACTIVATION, // bateu nos 87 dias -> lança o primeiro aviso
    INACTIVATE, // bateu os 90 dias -> lança aviso e marca conta como inativa

    WARN_ANONYMIZATION, // bateu nos 117 dias -> lança aviso de anonimação
    ANONYMIZE, // bateu nos 120 dias -> lança aviso e anonimiza a conta

    // apenas para contas UNASSIGNED que nunca entraram em um customer
    WARN_REMOVAL,
    REMOVE
}

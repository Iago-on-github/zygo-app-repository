package com.travel_system.backend_app.model.enums;

/*
* representa o atual estágio de inatividade do usuário no sistema
*
* usado para envio de notificações, pushes de email e anonimações no sistema
* */

public enum InactivityStage {
    INACTIVATION_WARNED, // lembrete do dia 87 enviado
    ANONYMIZATION_WARNED, // lembrete do dia 117 enviado
    REMOVAL_WARNED; // lembrete da conta UNASSIGNED enviado
}

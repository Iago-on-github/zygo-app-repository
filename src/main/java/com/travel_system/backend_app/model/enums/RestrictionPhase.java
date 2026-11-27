package com.travel_system.backend_app.model.enums;

/*
* usado para sinalizar aviso ou bloqueamento para o user
*
* os avisos não contam para o nível de bloqueio de forma efetiva. Eles são apenas para representar o que acontece em cada level em específico
* ex.: se uma determinada situação for APENAS warning, é possível classifica-la como LVL_3. Isso nao vai bloquear o uso efetivamente, mas vai especificar que
* esse aviso gera um bloqueio de lvl 3 se nao for regularizado
* */

public enum RestrictionPhase {
    WARNING,
    BLOCK
}

package com.travel_system.backend_app.policy;

/*
* responsável por centralizar as políticas que envolvem os estudantes menores de idade
* */

import com.travel_system.backend_app.config.constants.MinorStudentsConstraint;
import com.travel_system.backend_app.model.enums.MinorResponsibleWarningAction;
import com.travel_system.backend_app.model.enums.MinorResponsibleWarningStage;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Objects;

/*
* o bloqueio em si não gera aviso, os avisos apenas antecedem o bloqueio
*
* o limitDate não age no exato momento e sim 1d depois. O cálculo padrão para ação do limitDate é limitDate + 1;
* */

@Component
public class MinorResponsiblePolicy {

    public MinorResponsiblePolicy() {}

    public LocalDate calculateLimitDate(LocalDate withoutResponsibleSince, LocalDate requireResponsibleForMinorSince) {
        // início: a data mais recente; sem a data do estudante, conta a partir da exigência
        LocalDate start = withoutResponsibleSince.isAfter(requireResponsibleForMinorSince) ? withoutResponsibleSince : requireResponsibleForMinorSince;

        // último dia permitido (limitDate)
        return start.plusDays(MinorStudentsConstraint.MINOR_RESPONSIBLE_DEADLINE_DAYS);
    }

    /*
    * realiza o cálculo com base nas datas limites (armazenadas e as novas calculadas) e no estágio atual
    * devolvendo a decisão
    * */
    public MinorResponsibleWarningAction decision(MinorResponsibleWarningStage stage, LocalDate storageLimitDate, LocalDate calculatedLimitDate, LocalDate today) {
        // já bloqueado, bloqueio não gera aviso
        if (today.isAfter(calculatedLimitDate)) {
            return MinorResponsibleWarningAction.NONE;
        }

        // a partir daqui, faltam 3 dias ou menos para o bloqueio (que começa em limitDate + 1)
        boolean beforeBlockWindow = !today.isBefore(calculatedLimitDate.minusDays(2));

        // novo ciclo, nenhum aviso ainda, ou o aviso anterior era de outro prazo
        if (stage == null || !Objects.equals(storageLimitDate, calculatedLimitDate)) {
            return beforeBlockWindow ? MinorResponsibleWarningAction.WARN_BEFORE_BLOCK : MinorResponsibleWarningAction.WARN_STARTED;
        }

        if (stage == MinorResponsibleWarningStage.STARTED && beforeBlockWindow) {
            return MinorResponsibleWarningAction.WARN_BEFORE_BLOCK;
        }

        return MinorResponsibleWarningAction.NONE;
    }
}

package com.travel_system.backend_app.policy;

import com.travel_system.backend_app.config.constants.GlobalAppConstants;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InactivityAction;
import com.travel_system.backend_app.model.enums.InactivityStage;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.projections.UserAccountInactivityView;
import com.travel_system.backend_app.repository.ResponsibleAdultRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import org.checkerframework.checker.units.qual.C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/*
* resposável por gerir os cálculos de inatividade de contas no sistema
*
* devolve a ação a partir da situação da conta e da data de (hoje)
*
* garante que uma ação só aconteça caso o prazo de lembrete fixo já tenha sido enviado há pelo menos (REMAINDER_DAYS_BEFORE)
* */

@Component
public class InactivityAccountPolicy {
    private final Logger log = LoggerFactory.getLogger(InactivityAccountPolicy.class);

    /*
    * decide a ação a ser retornada a partir da situação atual da conta
    *
    * a data não é construída a partir do timezone do customer pois aqui trata de contas sem customer também
    * */
    public InactivityAction decide(UserAccountInactivityView account, Instant now) {
        Instant lastActivity = account.getLastActivityAt();
        Instant inactiveAt = account.getInactiveAt();
        InactivityStage stage = account.getInactivityStage();

        /*
         * se não houver atividade por 90d na conta lida como deleção direta
         * o primeiro aviso ocorre a partir do cálculo entre "UNASSIGNED_REMOVAL_DAYS" - "REMINDER_DAYS_BEFORE"
         * */
        if (account.getUserAccountType() == UserAccountType.UNASSIGNED) {
            return decideUnassigned(account, stage, lastActivity, now);
        }

        // primeira fase, ainda ativa
        if (inactiveAt == null) {
            if (stage == null && !now.isBefore(lastActivity.plus(GlobalAppConstants.DAYS_UNTIL_INACTIVITY_LIMIT - GlobalAppConstants.REMINDER_DAYS_BEFORE, ChronoUnit.DAYS))) {
                return InactivityAction.WARN_INACTIVATION;
            }

            if (stage == InactivityStage.INACTIVATION_WARNED && !now.isBefore(lastActivity.plus(GlobalAppConstants.DAYS_UNTIL_INACTIVITY_LIMIT, ChronoUnit.DAYS))
                    && reminderPeriodElapsed(account.getInactivityStageAt(), now)) {
                return InactivityAction.INACTIVATE;
            }

            return InactivityAction.NONE;
        }

        // segunda fase já inativa
        if (stage == InactivityStage.INACTIVATION_WARNED && !now.isBefore(inactiveAt.plus(GlobalAppConstants.DAYS_UNTIL_ANONYMIZATION_LIMIT - GlobalAppConstants.REMINDER_DAYS_BEFORE, ChronoUnit.DAYS))) {
            return InactivityAction.WARN_ANONYMIZATION;
        }

        if (stage == InactivityStage.ANONYMIZATION_WARNED && !now.isBefore(inactiveAt.plus(GlobalAppConstants.DAYS_UNTIL_ANONYMIZATION_LIMIT, ChronoUnit.DAYS))
                && reminderPeriodElapsed(account.getInactivityStageAt(), now)) {
            return InactivityAction.ANONYMIZE;
        }

        return InactivityAction.NONE;
    }

    private InactivityAction decideUnassigned(UserAccountInactivityView account, InactivityStage stage, Instant lastActivity, Instant now) {
        // lembrete 03 dias antes
        if (stage == null) {
            if (!now.isBefore(lastActivity.plus(GlobalAppConstants.DAYS_UNTIL_UNASSIGNED_REMOVAL_LIMIT - GlobalAppConstants.REMINDER_DAYS_BEFORE, ChronoUnit.DAYS))) {
                return InactivityAction.WARN_REMOVAL;
            }

            return InactivityAction.NONE;
        }

        // devolve o remove em si
        if (stage == InactivityStage.REMOVAL_WARNED && !now.isBefore(lastActivity.plus(GlobalAppConstants.DAYS_UNTIL_UNASSIGNED_REMOVAL_LIMIT, ChronoUnit.DAYS)) &&
                reminderPeriodElapsed(account.getInactivityStageAt(), now)) {
            return InactivityAction.REMOVE;
        }

        return InactivityAction.NONE;
    }

    /*
     * data efetiva de uma ação: a mais tardia entre o prazo (base + dias)
     * e o fim do período mínimo de aviso (agora + REMINDER_DAYS_BEFORE),
     * para que o usuário nunca tenha menos de 3 dias entre o aviso e a ação
     * */
    public Instant effectiveDate(Instant base, long days, Instant now) {
        Instant deadline = base.plus(days, ChronoUnit.DAYS);
        Instant afterReminder = now.plus(GlobalAppConstants.REMINDER_DAYS_BEFORE, ChronoUnit.DAYS);

        return deadline.isAfter(afterReminder) ? deadline : afterReminder;
    }

    // o lembrete foi enviado há pelo menos REMINDER_DAYS_BEFORE dias
    private static boolean reminderPeriodElapsed(Instant stageAt, Instant now) {
        return stageAt != null && !now.isBefore(stageAt.plus(GlobalAppConstants.REMINDER_DAYS_BEFORE, ChronoUnit.DAYS));
    }

}


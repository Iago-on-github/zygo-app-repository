package com.travel_system.backend_app.rules;

import com.travel_system.backend_app.interfaces.RestrictionRule;
import com.travel_system.backend_app.model.dtos.ownApi.AccessRestriction;
import com.travel_system.backend_app.model.dtos.ownApi.RegistrationStatusResult;
import com.travel_system.backend_app.model.dtos.ownApi.RestrictionSubject;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.policy.RegistrationClosurePolicy;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.RegistrationStatusProvider;
import com.travel_system.backend_app.utils.DateTimeFormats;
import org.checkerframework.checker.units.qual.A;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import static com.travel_system.backend_app.model.enums.RegistrationGraceReason.*;
import static com.travel_system.backend_app.policy.RegistrationClosurePolicy.RESUBMIT_AFTER_REJECTION_DAYS;

/*
*responsável por gerenciar a situação da matrícula (o resultado do provider) em uma restrição de acesso. Aplicável apenas para Estudantes e Motoristas
*
* responde "essa situação gera aviso, bloqueio ou nada"?
* */

@Component
public class RegistrationStatusRule implements RestrictionRule {

    private final RegistrationStatusProvider registrationStatusProvider;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public RegistrationStatusRule(RegistrationStatusProvider registrationStatusProvider ) {
        this.registrationStatusProvider = registrationStatusProvider;
    }

    @Override
    public boolean appliesTo(UserAccountType type) {
        return type == UserAccountType.STUDENT || type == UserAccountType.DRIVER;
    }

    @Override
    public Optional<AccessRestriction> evaluate(RestrictionSubject subject) {
        RegistrationStatusResult registrationStatusResult = subject.userType() == UserAccountType.STUDENT
                ? registrationStatusProvider.forStudent(subject.customerId(), subject.userProfileId())
                : registrationStatusProvider.forDriver(subject.customerId(), subject.userProfileId());

        return toRestriction(registrationStatusResult);
    }

    /*
     * converte a situação calculada da matrícula em restrição
     * vazio quando a situação não gera aviso nem bloqueio
     * */
    private Optional<AccessRestriction> toRestriction(RegistrationStatusResult result) {
        return switch (result.status()) {
            case ACTIVE -> renewalWindowWarning(result);

            case GRACE -> graceWarning(result);

            case PENDING -> block(
                    RestrictionCode.REGISTRATION_PENDING,
                    "Sua matrícula está aguardando aprovação. O acesso será liberado após a análise.");

            case EXPIRED -> block(
                    RestrictionCode.REGISTRATION_EXPIRED,
                    "Sua matrícula venceu. Renove para voltar a utilizar o transporte.");

            case CLOSED -> block(
                    RestrictionCode.REGISTRATION_CLOSED,
                    "Sua matrícula foi encerrada. Solicite uma nova matrícula para voltar a utilizar o transporte.");

            case NONE -> block(
                    RestrictionCode.REGISTRATION_MISSING,
                    "Você ainda não possui matrícula. Envie a sua para utilizar o transporte.");
        };
    }

    // janela aberta e renovação ainda não iniciada
    private Optional<AccessRestriction> renewalWindowWarning(RegistrationStatusResult result) {
        if (!result.windowOpen() || result.renewalInProgress()) {
            return Optional.empty();
        }

        LocalDate termEnd = result.deadlines().termEnd();

        return warning(
                RestrictionCode.REGISTRATION_RENEWAL_WINDOW_OPEN,
                "A renovação da sua matrícula está aberta. Renove até " + termEnd.format(DATE_FORMAT) + ".",
                termEnd);
    }

    // só a carência padrão e o prazo após rejeição geram aviso
    private Optional<AccessRestriction> graceWarning(RegistrationStatusResult result) {
        LocalDate deadline = result.deadline();

        return switch (result.graceReason()) {
            case STANDARD -> warning(
                    RestrictionCode.REGISTRATION_IN_GRACE,
                    "Sua matrícula está em período de carência até " + deadline.format(DATE_FORMAT) + ". Renove para não perder o acesso.",
                    deadline);

            case RESUBMIT_AFTER_REJECTION -> warning(
                    RestrictionCode.REGISTRATION_RESUBMIT_REQUIRED,
                    "Sua renovação foi rejeitada. Corrija e reenvie até " + deadline.format(DATE_FORMAT) + ".",
                    deadline);

            // renovação em análise ou sem próximo período
            case RENEWAL_UNDER_REVIEW, NEXT_TERM_MISSING -> Optional.empty();
        };
    }

    private Optional<AccessRestriction> warning(RestrictionCode code, String message, LocalDate deadline) {
        return Optional.of(new AccessRestriction(code, RestrictionLevel.LEVEL_3, RestrictionPhase.WARNING, message, deadline));
    }

    private Optional<AccessRestriction> block(RestrictionCode code, String message) {
        return Optional.of(new AccessRestriction(code, RestrictionLevel.LEVEL_3, RestrictionPhase.BLOCK, message, null));
    }

}

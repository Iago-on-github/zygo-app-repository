package com.travel_system.backend_app.rules;

import com.travel_system.backend_app.config.constants.MinorStudentsConstraint;
import com.travel_system.backend_app.interfaces.RestrictionRule;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.dtos.ownApi.AccessRestriction;
import com.travel_system.backend_app.model.dtos.ownApi.RestrictionSubject;
import com.travel_system.backend_app.model.enums.RestrictionCode;
import com.travel_system.backend_app.model.enums.RestrictionLevel;
import com.travel_system.backend_app.model.enums.RestrictionPhase;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.projections.CustomerMinorRequirementView;
import com.travel_system.backend_app.projections.StudentMinorView;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Period;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

/*
* responsável por gerenciar o bloqueio de embarque em viagens (lvl 1) do estudante menor de idade que está sem nenhum responsável vinculado
*
* só aplicável quando o customer exige isso, e nunca aplicável de imediato, há um prazo de aviso antes do bloqueio
* */

@Component
public class MinorWithoutResponsibleRule implements RestrictionRule {
    private final Logger log = LoggerFactory.getLogger(MinorWithoutResponsibleRule.class);

    private static final int ADULT_AGE = 18;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CustomerRepository customerRepository;
    private final StudentRepository studentRepository;
    private final CustomerTimeService customerTimeService;

    public MinorWithoutResponsibleRule(CustomerRepository customerRepository, StudentRepository studentRepository, CustomerTimeService customerTimeService) {
        this.customerRepository = customerRepository;
        this.studentRepository = studentRepository;
        this.customerTimeService = customerTimeService;
    }

    @Override
    public boolean appliesTo(UserAccountType type) {
        return type == UserAccountType.STUDENT;
    }

    @Override
    public Optional<AccessRestriction> evaluate(RestrictionSubject subject) {
        UUID customerId = subject.customerId();

        // se o customer não exigir vinculo, apenas não faz nada
        Optional<CustomerMinorRequirementView> requirement = findActiveRequirement(customerId);

        if (requirement.isEmpty()) {
            return Optional.empty();
        }

        Optional<StudentMinorView> student = studentRepository.findMinorViewById(subject.userProfileId(), customerId);

        if (student.isEmpty()) {
            return Optional.empty();
        }

        LocalDate today = customerTimeService.today(customerId);

        if (!isMinorWithoutResponsible(student.get(), today)) {
            return Optional.empty();
        }

        LocalDate limitDate = resolveLimitDate(student.get(), requirement.get(), today);

        return Optional.of(toRestriction(limitDate, today));
    }

    // devolve a exigência apenas se estiver ligada
    private Optional<CustomerMinorRequirementView> findActiveRequirement(UUID customerId) {
        return customerRepository.findMinorRequirementById(customerId)
                .filter(requirement -> Boolean.TRUE.equals(requirement.getRequired()));
    }

    // menor de idade e sem nenhum responsável vinculado
    private boolean isMinorWithoutResponsible(StudentMinorView student, LocalDate today) {
        boolean minor = Period.between(student.getBirthDate(), today).getYears() < ADULT_AGE;

        return minor && !Boolean.TRUE.equals(student.getHasResponsible());
    }

    /*
     * último dia permitido = início + prazo fixo
     * início = a data mais recente entre ficar sem responsável e a ativação da exigência,
     * para que estudantes há muito tempo sem responsável não sejam bloqueados de imediato
     * */
    private LocalDate resolveLimitDate(StudentMinorView student, CustomerMinorRequirementView requirement, LocalDate today) {
        LocalDate requiredSince = requirement.getRequiredSince();

        // defensivo, pq o check no banco já impede a exigência ligada sem data de ativação
        if (requiredSince == null) {
            log.warn("[MinorWithoutResponsibleRule] - exigência ligada sem data de ativação, considerando a data atual.");

            requiredSince = today;
        }

        LocalDate withoutResponsibleSince = student.getWithoutResponsibleSince();

        if (withoutResponsibleSince == null) {
            log.warn("[MinorWithoutResponsibleRule] - estudante sem responsável e sem 'withoutResponsibleSince', usando a data de ativação.");
        }

        LocalDate start = withoutResponsibleSince == null || withoutResponsibleSince.isBefore(requiredSince)
                ? requiredSince
                : withoutResponsibleSince;

        return start.plusDays(MinorStudentsConstraint.MINOR_RESPONSIBLE_DEADLINE_DAYS);
    }

    // até o último dia permitido lida como aviso, após isso como bloqueio de embarque
    private AccessRestriction toRestriction(LocalDate limitDate, LocalDate today) {
        if (!today.isAfter(limitDate)) {
            return new AccessRestriction(
                    RestrictionCode.MINOR_WITHOUT_RESPONSIBLE,
                    RestrictionLevel.LEVEL_1,
                    RestrictionPhase.WARNING,
                    "Você precisa ter um responsável vinculado até " + limitDate.format(DATE_FORMAT) + " para continuar participando das viagens.",
                    limitDate);
        }

        return new AccessRestriction(
                RestrictionCode.MINOR_WITHOUT_RESPONSIBLE,
                RestrictionLevel.LEVEL_1,
                RestrictionPhase.BLOCK,
                "Sem um responsável vinculado, você não pode entrar em viagens. Peça a um responsável para se vincular a você.",
                limitDate);
    }

}

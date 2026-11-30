package com.travel_system.backend_app.jobs;

import com.travel_system.backend_app.config.constants.SchedulerConstraints;
import com.travel_system.backend_app.model.enums.MinorResponsibleWarningAction;
import com.travel_system.backend_app.policy.MinorResponsiblePolicy;
import com.travel_system.backend_app.projections.StudentResponsibleRequirementView;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.MinorResponsibleWarningService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.UUID;

@Component
public class MinorStudentJobs {
    private final Logger log = LoggerFactory.getLogger(MinorStudentJobs.class);

    private final StudentRepository studentRepository;

    private final MinorResponsiblePolicy minorResponsiblePolicy;

    private final MinorResponsibleWarningService minorResponsibleWarningService;
    private final CustomerTimeService customerTimeService;

    private final TransactionTemplate transactionTemplate;

    public MinorStudentJobs(StudentRepository studentRepository, MinorResponsiblePolicy minorResponsiblePolicy, MinorResponsibleWarningService minorResponsibleWarningService, CustomerTimeService customerTimeService, TransactionTemplate transactionTemplate) {
        this.studentRepository = studentRepository;
        this.minorResponsiblePolicy = minorResponsiblePolicy;
        this.minorResponsibleWarningService = minorResponsibleWarningService;
        this.customerTimeService = customerTimeService;
        this.transactionTemplate = transactionTemplate;
    }

    /*
    *
    * */

    @Scheduled(cron = "0 0 9 * * *", zone = SchedulerConstraints.SCHEDULER_ZONE)
    public void sendRequireResponsibleReminder() {
        LocalDate minorBirthDate = LocalDate.now(ZoneId.of(SchedulerConstraints.SCHEDULER_ZONE)).minusYears(18);

        // realiza a busca das candidatas
        for (StudentResponsibleRequirementView candidate : studentRepository.findResponsibleRequirementCandidates(minorBirthDate)) {
            UUID customerId = candidate.getCustomerId();

            try {
                LocalDate today = customerTimeService.today(customerId);

                // verifica a idade novamente
                int years = Period.between(candidate.getBirthdate(), today).getYears();

                // apenas continua o laço sem apresentar nada, não é erro ou comportamento inesperado
                if (years >= 18) {
                    continue;
                }

                // realiza o cálculo do limitDate e chama o método de decisão
                LocalDate limitDate = minorResponsiblePolicy.calculateLimitDate(
                        candidate.getWithoutResponsibleSince(),
                        candidate.getRequireResponsibleForMinorSince());

                MinorResponsibleWarningAction decision = minorResponsiblePolicy.decision(candidate.getMinorResponsibleWarningStage(), candidate.getMinorResponsibleWarnedLimitDate(), limitDate, today);

                switch (decision) {
                    // caso a decisão não seja NONE, chama o service em uma transição isolada para cada estudante
                    case WARN_STARTED, WARN_BEFORE_BLOCK ->
                            transactionTemplate.executeWithoutResult(status -> minorResponsibleWarningService
                                    .processStudentMinorAfterDecision(candidate, decision, limitDate));
                }

            } catch (Exception e) {
                log.warn("[sendRequireResponsibleReminder] - ocorreu um erro durante o processamento do job para o estudante: {} ", candidate.getStudentId());
            }
        }

    }
}

package com.travel_system.backend_app.jobs;

import com.travel_system.backend_app.config.constants.SchedulerConstraints;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.ProfileRef;
import com.travel_system.backend_app.model.enums.InactivityAction;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.policy.InactivityAccountPolicy;
import com.travel_system.backend_app.projections.UserAccountInactivityView;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.AccountInactivityService;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
public class InactivityAccountJobs {
    private final Logger log = LoggerFactory.getLogger(InactivityAccountJobs.class);

    private final UserAccountRepository userAccountRepository;

    private final InactivityAccountPolicy inactivityAccountPolicy;

    private final AccountInactivityService accountInactivityService;
    private final CustomerTimeService customerTimeService;

    private final TransactionTemplate transactionTemplate;

    // entidades que podem ser inativadas do sistema
    private static final List<UserAccountType> ALLOWED_ENTITIES_TYPE = List.of(UserAccountType.STUDENT, UserAccountType.DRIVER, UserAccountType.RESPONSIBLE_ADULT, UserAccountType.UNASSIGNED);

    public InactivityAccountJobs(UserAccountRepository userAccountRepository, InactivityAccountPolicy inactivityAccountPolicy, AccountInactivityService accountInactivityService, CustomerTimeService customerTimeService, PlatformTransactionManager platformTransactionManager) {
        this.userAccountRepository = userAccountRepository;
        this.inactivityAccountPolicy = inactivityAccountPolicy;
        this.accountInactivityService = accountInactivityService;
        this.customerTimeService = customerTimeService;
        this.transactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /*
    * roda dirariamente fora do horário dos demais jobs
    * */
    @Scheduled(cron = "0 0 02 * * *", zone = SchedulerConstraints.SCHEDULER_ZONE) // executa todos os dias as 02h da manha de sp
    public void inactiveAccountJobs() {
        Instant now = customerTimeService.instant();

        Instant minLastActivity = now.minus(87, ChronoUnit.DAYS);

        /*
         * busca em lote todas as entidades elegíveis (tipo e apenas as com ao menos (INACTIVATION_DAYS - REMINDER_DAYS_BEFORE) dias de inatividade
         * */
        List<UserAccountInactivityView> inactivityCandidates = userAccountRepository.findInactivityCandidates(minLastActivity, ALLOWED_ENTITIES_TYPE);

        for (UserAccountInactivityView account : inactivityCandidates) {
            try {
                // define o customerId usado pelos serviços internos
                TenantContext.setCurrentTenant(account.getCustomerId());

                transactionTemplate.executeWithoutResult(status -> {

                    InactivityAction action = inactivityAccountPolicy.decide(account, now);

                    switch (action) {
                        case WARN_INACTIVATION -> accountInactivityService.warnInactivation(account, now);
                        case INACTIVATE -> accountInactivityService.inactivate(account, now);

                        case WARN_ANONYMIZATION -> accountInactivityService.warnAnonymization(account, now);
                        case ANONYMIZE -> accountInactivityService.anonymize(account, now);

                        case WARN_REMOVAL -> accountInactivityService.warnRemoval(account, now);
                        case REMOVE -> accountInactivityService.removal(account, now);
                    }

                });
            } catch (Exception e) {
                log.warn("[inactiveAccountJobs] - ocorreu um erro durante o processo de inativação, id: {}, ex.: {} ", account.getUserAccountId()   , e.getMessage());

            } finally {
                // limpa o customerId após a execução
                TenantContext.removeCurrentTenant();
            }
        }

    }
}

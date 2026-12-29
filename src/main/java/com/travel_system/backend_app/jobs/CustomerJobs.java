package com.travel_system.backend_app.jobs;

import com.travel_system.backend_app.config.constants.SchedulerConstraints;
import com.travel_system.backend_app.infrastructure.BaseTenantEntity;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.model.Administrator;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.AdministratorRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.CustomerMembershipService;
import com.travel_system.backend_app.service.CustomerNotificationService;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static com.travel_system.backend_app.config.constants.SchedulerConstraints.SCHEDULER_ZONE;

@Component
public class CustomerJobs {
    private final Logger log = LoggerFactory.getLogger(CustomerJobs.class);

    private final CustomerRepository customerRepository;
    private final UserAccountRepository userAccountRepository;

    private final CustomerMembershipService customerMembershipService;
    private final CustomerTimeService customerTimeService;
    private final CustomerNotificationService customerNotificationService;

    /*
     * tempo até os usuários do customer serem desvinculados via job
     * */
    @Value("${customer.deactivation-grace-period}")
    private Duration deactivationGracePeriod;

    private final TransactionTemplate transactionTemplate;

    public CustomerJobs(CustomerRepository customerRepository, UserAccountRepository userAccountRepository, CustomerMembershipService customerMembershipService, CustomerTimeService customerTimeService, CustomerNotificationService customerNotificationService, TransactionTemplate transactionTemplate) {
        this.customerRepository = customerRepository;
        this.userAccountRepository = userAccountRepository;
        this.customerMembershipService = customerMembershipService;
        this.customerTimeService = customerTimeService;
        this.customerNotificationService = customerNotificationService;
        this.transactionTemplate = transactionTemplate;
    }

    /*
    * envia lembretes a cada 1d (seg-sex) para os administradores do espaço lembrando de modifcar/confirmar o timezone deles
    * envia apenas para customers cujo existem ao menos 1 admin ativo
    * envia apenas para customers cujo ainda não confirmaram o timezone
    * */
    @Scheduled(cron = "0 0 10 * * MON-FRI", zone = SchedulerConstraints.SCHEDULER_ZONE)
    public void sendTimeZoneNotification() {
        List<UUID> allByTimeZoneConfirmedFalse = customerRepository.findAllByTimeZoneConfirmedFalse();

        try {
            // notifica cada administrador a partir do customer
            customerNotificationService.sendConfirmTimezoneNotificationToAdmin(allByTimeZoneConfirmedFalse);
        } catch (Exception e) {
            log.warn("Ocorreu um erro durante o envio da notificação ao firebase", e);
        }
    }

    /*
    * responsável por remover os usuários do customer assim que o threshold for atingido
    *
    * roda de hora em hora
    * */
    @Scheduled(cron = "0 0 1 * * *", zone = SchedulerConstraints.SCHEDULER_ZONE)
    public void unlinkUsersFromCustomer() {
        Instant threshold = instant().minus(deactivationGracePeriod);

        List<UUID> customersPendingUnlink = customerRepository.findCustomersPendingUnlink(threshold);

        for (UUID customerId : customersPendingUnlink) {
            TenantContext.setCurrentTenant(customerId);

            try {
                List<UUID> userAccountIds = userAccountRepository.findAllUserProfileByCustomerId(customerId);
                int failures = 0;

                for (UUID userAccountId : userAccountIds) {
                    try {
                        transactionTemplate.executeWithoutResult(status -> {
                            // se reativado no meio da execução  interrompe sem desvincular
                            if (customerRepository.existsByIdAndStatus(customerId, GeneralStatus.ACTIVE)) {
                                return;
                            }

                            UserAccount user = userAccountRepository.findById(userAccountId).orElse(null);

                            if (user == null || user.getUserAccountType() == UserAccountType.UNASSIGNED) {
                                return;
                            }

                            customerMembershipService.resetToUnassigned(user, TokenRevokedReason.CUSTOMER_DEACTIVATE);
                        });
                    } catch (Exception e) {
                        failures++;
                        log.error("[unlinkUsersFromCustomer] - falha ao desvincular o usuário {} do customer {}", userAccountId, customerId, e);
                    }
                }

                // só marca quando ninguém falhou; a query confere status INACTIVE e users_unlinked_at nulo
                if (failures == 0) {
                    customerRepository.updateUsersUnlinkedAt(customerId, instant());
                }
            } finally {
                TenantContext.removeCurrentTenant();
            }
        }

    }

    private Instant instant() {
        return customerTimeService.instant();
    }

}

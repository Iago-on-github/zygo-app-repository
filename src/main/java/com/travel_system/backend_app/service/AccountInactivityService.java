package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.constants.GlobalAppConstants;
import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.events.StatusCacheInvalidationEvent;
import com.travel_system.backend_app.events.inactivation.AccountAnonymizationWarningEvent;
import com.travel_system.backend_app.events.inactivation.AccountInactivatedEvent;
import com.travel_system.backend_app.events.inactivation.push_email.AccountInactivationWarningEvent;
import com.travel_system.backend_app.events.inactivation.push_email.UnassignedAccountRemovalWarningEvent;
import com.travel_system.backend_app.model.ResponsibleAdult;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.policy.InactivityAccountPolicy;
import com.travel_system.backend_app.projections.UserAccountInactivityView;
import com.travel_system.backend_app.repository.ResponsibleAdultRepository;
import com.travel_system.backend_app.repository.TransportRegistrationRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static com.travel_system.backend_app.config.constants.GlobalAppConstants.DAYS_UNTIL_ANONYMIZATION_LIMIT;
import static com.travel_system.backend_app.config.constants.GlobalAppConstants.REMINDER_DAYS_BEFORE;


/*
* cuida de todo o processo de inatividade de cada conta individualmente
* responsável por atualizar a conta, realizar mudanças relacionadas à inativação, matrícula, evento, cache,
* publicação d eventos...
* */

@Service
public class AccountInactivityService {

    private final UserAccountRepository userAccountRepository;
    private final ResponsibleAdultRepository responsibleAdultRepository;
    private final TransportRegistrationRepository transportRegistrationRepository;

    private final InactivityAccountPolicy inactivityAccountPolicy;

    private final AccountAnonymizationService accountAnonymizationService;

    private final ApplicationEventPublisher eventPublisher;

    public AccountInactivityService(UserAccountRepository userAccountRepository, ResponsibleAdultRepository responsibleAdultRepository, TransportRegistrationRepository transportRegistrationRepository, InactivityAccountPolicy inactivityAccountPolicy, AccountAnonymizationService accountAnonymizationService, ApplicationEventPublisher eventPublisher) {
        this.userAccountRepository = userAccountRepository;
        this.responsibleAdultRepository = responsibleAdultRepository;
        this.transportRegistrationRepository = transportRegistrationRepository;
        this.inactivityAccountPolicy = inactivityAccountPolicy;
        this.accountAnonymizationService = accountAnonymizationService;

        this.eventPublisher = eventPublisher;
    }

    // aviso de inativação 3d antes de começar o processo
    @Transactional
    public void warnInactivation(UserAccountInactivityView account, Instant now) {
        UserAccount userAccount = userAccountRepository.findById(account.getUserAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se a conta não estiver com registro de inatividade ou o registro de inatividade presente não é mais o mesmo da view
        // (que pode ter sido modificada durante o processamento, ou seja, usuário voltou a utilizar a aplicação)
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(account.getLastActivityAt())) {
            return;
        }

        userAccount.setInactivityState(InactivityStage.INACTIVATION_WARNED);
        userAccount.setInactivityStageAt(now);

        // calcula os dias até a inativação
        Instant inactivationDate = inactivityAccountPolicy.effectiveDate(
                account.getLastActivityAt(),
                GlobalAppConstants.DAYS_UNTIL_INACTIVITY_LIMIT,
                now
        );

        // evento de lembrete
        eventPublisher.publishEvent(new AccountInactivationWarningEvent(userAccount.getId(), userAccount.getUserAccountType(), account.getCustomerId(), account.getLastActivityAt(), inactivationDate));

        userAccountRepository.save(userAccount);
    }

    // realiza a inativação da conta + aviso de lembrete de inativação
    @Transactional
    public void inactivate(UserAccountInactivityView account, Instant now) {
        UserAccount userAccount = userAccountRepository.findById(account.getUserAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se a conta não estiver com registro de inatividade ou o registro de inatividade presente não é mais o mesmo da view
        // (que pode ter sido modificada durante o processamento, ou seja, usuário voltou a utilizar a aplicação)
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(account.getLastActivityAt())) {
            return;
        }

        userAccount.setInactiveAt(now);

        // matrícula passa a ser inactive
        if (account.getUserAccountType() == UserAccountType.STUDENT || account.getUserAccountType() == UserAccountType.DRIVER) {
            transportRegistrationRepository.inactiveRegistrationById(account.getOwnerId(), TransportRegistrationStatus.INACTIVE, TransportRegistrationStatus.ACTIVE);
        }

        // limpeza de cache remancesnte
        // registro
        eventPublisher.publishEvent(new StatusCacheInvalidationEvent(account.getCustomerId(), ownerBuilt(account.getOwnerId(), account.getUserAccountType())));

        // cache de restrições
        eventPublisher.publishEvent(new ClearRestrictionCacheEvent(account.getUserAccountId()));

        Instant anonymizationDate = now.plus(DAYS_UNTIL_ANONYMIZATION_LIMIT, ChronoUnit.DAYS);

        // evento de inativação em si
        eventPublisher.publishEvent(new AccountInactivatedEvent(account.getUserAccountId(), userAccount.getUserAccountType(), account.getCustomerId(), account.getOwnerId(), userAccount.getInactiveAt(), anonymizationDate));

        userAccountRepository.save(userAccount);
    }

    // aviso de anonimação 3d antes de começar o processo
    @Transactional
    public void warnAnonymization(UserAccountInactivityView account, Instant now) {
        UserAccount userAccount = userAccountRepository.findById(account.getUserAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se a conta não estiver com registro de inatividade ou o registro de inatividade presente não é mais o mesmo da view
        // (que pode ter sido modificada durante o processamento, ou seja, usuário voltou a utilizar a aplicação)
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(account.getLastActivityAt())) {
            return;
        }

        userAccount.setInactivityState(InactivityStage.ANONYMIZATION_WARNED);
        userAccount.setInactivityStageAt(now);

        /*
        * calcula data a anonimzação
        * a data é a mais tardia entre o prazo e os 3 dias após este aviso
        * */
        Instant anonymizationDate = inactivityAccountPolicy.effectiveDate(
                account.getInactiveAt(),
                DAYS_UNTIL_ANONYMIZATION_LIMIT,
                now);

        // evento de lembrete
        eventPublisher.publishEvent(new AccountAnonymizationWarningEvent(userAccount.getId(), userAccount.getUserAccountType(), account.getCustomerId(), anonymizationDate));

        userAccountRepository.save(userAccount);
    }

    // aviso final de anonimaçao + realiza a ação de anonimizar
    @Transactional
    public void anonymize(UserAccountInactivityView account, Instant now) {
        UserAccount userAccount = userAccountRepository.findById(account.getUserAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se a conta não estiver com registro de inatividade ou o registro de inatividade presente não é mais o mesmo da view
        // (que pode ter sido modificada durante o processamento, ou seja, usuário voltou a utilizar a aplicação)
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(account.getLastActivityAt())) {
            return;
        }

        // caso seja um responsável com alunos retorna sem anonimizar e zera o estágio
        // para prevenir que haja inativação entre o tempo da consulta no job e a anonimação de fato se um estudante for vinculado no exato momento
        if (account.getUserAccountType() == UserAccountType.RESPONSIBLE_ADULT) {
            boolean hasStudents = responsibleAdultRepository.findByUserAccountId(account.getUserAccountId())
                    .map(responsible -> !responsible.getStudents().isEmpty())
                    .orElse(false);

            if (hasStudents) {
                userAccount.setInactivityState(null);
                userAccount.setInactivityStageAt(null);
                userAccount.setInactiveAt(null);

                return;
            }
        }

//        userAccount.setInactivityState(InactivityStage.ANONYMIZATION_WARNED);
        userAccount.setInactivityStageAt(now);

        accountAnonymizationService.anonymizeAccount(userAccount, AuditReason.INACTIVITY);
    }

    // aviso de remoção da conta 03 dias antes de começar de fato o processo
    @Transactional
    public void warnRemoval(UserAccountInactivityView account, Instant now) {
        UserAccount userAccount = userAccountRepository.findById(account.getUserAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se a conta não estiver com registro de inatividade ou o registro de inatividade presente não é mais o mesmo da view
        // (que pode ter sido modificada durante o processamento, ou seja, usuário voltou a utilizar a aplicação)
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(account.getLastActivityAt())) {
            return;
        }

        userAccount.setInactivityState(InactivityStage.REMOVAL_WARNED);
        userAccount.setInactivityStageAt(now);

        // calcula a data de remoção
        Instant removalDate = inactivityAccountPolicy.effectiveDate(
                account.getLastActivityAt(),
                GlobalAppConstants.DAYS_UNTIL_UNASSIGNED_REMOVAL_LIMIT,
                now
        );

        // evento de lembrete
        eventPublisher.publishEvent(new UnassignedAccountRemovalWarningEvent(userAccount.getId(), removalDate));

        userAccountRepository.save(userAccount);
    }

    @Transactional
    public void removal(UserAccountInactivityView account, Instant now) {
        UserAccount userAccount = userAccountRepository.findById(account.getUserAccountId()).orElse(null);

        if (userAccount == null) {
            return;
        }

        // se a conta não estiver com registro de inatividade ou o registro de inatividade presente não é mais o mesmo da view
        // (que pode ter sido modificada durante o processamento, ou seja, usuário voltou a utilizar a aplicação)
        if (userAccount.getLastActivityAt() == null || !userAccount.getLastActivityAt().equals(account.getLastActivityAt())) {
            return;
        }

        accountAnonymizationService.anonymizeAccount(userAccount, AuditReason.INACTIVITY);
    }

    private OwnerBuilt ownerBuilt(UUID ownerId, UserAccountType userAccountType) {
        OwnerType ownerType = OwnerType.STUDENT;

        if (userAccountType == UserAccountType.DRIVER) {
            ownerType = OwnerType.DRIVER;
        }

        return new OwnerBuilt(ownerType, ownerId);
    }
}

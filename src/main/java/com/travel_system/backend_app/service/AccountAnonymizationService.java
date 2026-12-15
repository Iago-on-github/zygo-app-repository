package com.travel_system.backend_app.service;

import com.travel_system.backend_app.auditing.UserAccountAuditing;
import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.events.ProfilePictureRemovedEvent;
import com.travel_system.backend_app.events.ResponsibleLinkChangedEvent;
import com.travel_system.backend_app.events.StatusCacheInvalidationEvent;
import com.travel_system.backend_app.events.inactivation.AccountAnonymizedEvent;
import com.travel_system.backend_app.events.inactivation.UnassignedAccountRemovedEvent;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.*;
import com.travel_system.backend_app.resolvers.RestrictionSubjectResolver;
import com.travel_system.backend_app.service.profilePicture.UserProfilePictureService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/*
* responsável por realizar a anonimação de contas inativas no sistema
*
* contra lógica de services de verificação e de limpeza de cache/atribuições. Realiza tbm as proprias limpezas
* */

@Service
public class AccountAnonymizationService {

    private final UserAccountRepository userAccountRepository;
    private final AdministratorRepository administratorRepository;
    private final StudentRepository studentRepository;
    private final DriverRepository driverRepository;
    private final CnhRepository cnhRepository;
    private final ResponsibleAdultRepository responsibleAdultRepository;
    private final PushNotificationDeviceTokenRepository pushNotificationDeviceTokenRepository;
    private final StudentRouteStopAssignmentRepository studentRouteStopAssignmentRepository;

    private final PasswordEncoder passwordEncoder;

    private final UserAccountAuditing auditing;

    private final RefreshTokenService refreshTokenService;
    private final RegistrationDataCleanupService registrationDataCleanupService;
    private final HealthDataCleanupService healthDataCleanupService;
    private final CustomerTimeService customerTimeService;
    private final UserProfilePictureService userProfilePictureService;

    private final ApplicationEventPublisher eventPublisher;

    public AccountAnonymizationService(UserAccountRepository userAccountRepository, AdministratorRepository administratorRepository, StudentRepository studentRepository, DriverRepository driverRepository, CnhRepository cnhRepository, ResponsibleAdultRepository responsibleAdultRepository, PushNotificationDeviceTokenRepository pushNotificationDeviceTokenRepository, StudentRouteStopAssignmentRepository studentRouteStopAssignmentRepository, RestrictionSubjectResolver restrictionSubjectResolver, RegistrationDataCleanupService registrationDataCleanupService, HealthDataCleanupService healthDataCleanupService, UserProfilePictureService userProfilePictureService, PasswordEncoder passwordEncoder, UserAccountAuditing auditing, RefreshTokenService refreshTokenService, CustomerTimeService customerTimeService, UserProfilePictureService userProfilePictureService1, ApplicationEventPublisher eventPublisher) {
        this.userAccountRepository = userAccountRepository;
        this.administratorRepository = administratorRepository;
        this.studentRepository = studentRepository;
        this.driverRepository = driverRepository;
        this.cnhRepository = cnhRepository;
        this.responsibleAdultRepository = responsibleAdultRepository;
        this.pushNotificationDeviceTokenRepository = pushNotificationDeviceTokenRepository;
        this.studentRouteStopAssignmentRepository = studentRouteStopAssignmentRepository;
        this.registrationDataCleanupService = registrationDataCleanupService;
        this.healthDataCleanupService = healthDataCleanupService;
        this.passwordEncoder = passwordEncoder;
        this.auditing = auditing;
        this.refreshTokenService = refreshTokenService;
        this.customerTimeService = customerTimeService;
        this.userProfilePictureService = userProfilePictureService1;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void anonymizeAccount(UserAccount account, AuditReason reason) {
        Instant now = customerTimeService.instant();

        // remove a conta direto para evita que o evento de anonymation seja duplicado
        if (account.getUserAccountType() == UserAccountType.UNASSIGNED && account.getFirstJoinedCustomerAt() == null) {
            deleteAccount(account);
            return;
        }

        // dados da conta
        account.setEmail(null);
        account.setAnonymizedAt(now);
        account.setPassword(generateRandomEncodedToken());
        pushNotificationDeviceTokenRepository.deleteAllByUserAccountId(account.getId());

        refreshTokenService.revokeAllForUser(account.getId(), TokenRevokedReason.ACCOUNT_ANONYMIZED);

        String profilePictureKey = userProfilePictureService.generateProfilePictureKey(account);

        clearDomainDataByType(account);

        // evento para limpeza de cache
        eventPublisher.publishEvent(new ClearRestrictionCacheEvent(account.getId()));

        // evento para logging de anonimação
        eventPublisher.publishEvent(new AccountAnonymizedEvent(account.getId(), now));

        // audit para anonimação
        auditing.registerAccountRemovalAudit(account.getId(), AuditAction.ANONYMIZED, reason, now);

        // evento para apagar foto de perfil
        eventPublisher.publishEvent(new ProfilePictureRemovedEvent(profilePictureKey));
    }

    /*
    * lida individualmente com cada tipo de entidade elegível
    * usa swith structure para, no futuro, caso uma nova entidade seja adc
    * aqui tbm seja obrigatório atualizar
    * */
    private void clearDomainDataByType(UserAccount account) {

        switch (account.getUserAccountType()) {
            case STUDENT -> clearStudentData(account.getId());
            case DRIVER -> clearDriverData(account.getId());
            case RESPONSIBLE_ADULT -> clearResponsibleData(account.getId());
            case ADMINISTRATOR -> clearAdministratorData(account.getId());
            case UNASSIGNED -> clearUnassignedAccounts(account);
        }
    }

    private void clearStudentData(UUID userAccountId) {
        Student student = studentRepository.findByUserAccountId(userAccountId)
                .orElse(null);

        if (student == null) {
            return;
        }

        // limpa os dados pessoais
        clearPersonalDataByType(student, Student.class);

        OwnerBuilt ownerBuilt = new OwnerBuilt(OwnerType.STUDENT, student.getId());

        // matrícula
        registrationDataCleanupService.deleteAllByOwner(ownerBuilt);

        // saúde
        healthDataCleanupService.deleteAllByOwner(ownerBuilt);

        // vínculo com responsável
        student.setResponsibleAdult(null);

        // dados de faculdade (limpa apenas a matrícula do seu curso na instituição)
        student.getEnrollments()
                .forEach(enrollment -> enrollment.setPoolOfEnrollment(null));

        student.setStatus(GeneralStatus.INACTIVE);

        // associação de rotas
        studentRouteStopAssignmentRepository.deleteAllByStudentId(student.getId());

        eventPublisher.publishEvent(new StatusCacheInvalidationEvent(student.getCustomerId(), ownerBuilt));

        studentRepository.save(student);
    }

    private void clearDriverData(UUID userAccountId) {
        Driver driver = driverRepository.findByUserAccountId(userAccountId).orElse(null);

        if (driver == null) {
            return;
        }

        // limpa os dados pessoais
        clearPersonalDataByType(driver, Driver.class);

        driver.setStatus(GeneralStatus.INACTIVE);

        OwnerBuilt ownerBuilt = new OwnerBuilt(OwnerType.DRIVER, driver.getId());

        // matrícula
        registrationDataCleanupService.deleteAllByOwner(ownerBuilt);

        // saúde
        healthDataCleanupService.deleteAllByOwner(ownerBuilt);

        // cnh
        cnhRepository.deleteById(driver.getCnh().getId());

        eventPublisher.publishEvent(new StatusCacheInvalidationEvent(driver.getCustomerId(), ownerBuilt));

        driverRepository.save(driver);
    }

    private void clearResponsibleData(UUID userAccountId) {
        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByUserAccountId(userAccountId).orElse(null);

        if (responsibleAdult == null) {
            return;
        }

        // limpa os dados pessoais
        clearPersonalDataByType(responsibleAdult, ResponsibleAdult.class);

        responsibleAdult.setStatus(GeneralStatus.INACTIVE);

        // alunos (o responsável só entra no processo caso não existam estudantes vinculados (sejam menores ou maiores, então não precisa operar aqui)
        // OU se foi o próprio responsável que realizou a solicitação para anonymação da sua conta

        LocalDate today = customerTimeService.today(responsibleAdult.getCustomerId());

        for (Student student : responsibleAdult.getStudents()) {
            student.setResponsibleAdult(null);
            student.setWithoutResponsibleSince(today);

            // a regra do menor depende do vínculo, então invalida o cache do estudante
            eventPublisher.publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));
        }

        responsibleAdult.getStudents().clear();

        responsibleAdultRepository.save(responsibleAdult);
    }

    private void clearAdministratorData(UUID userAccountId) {
        Administrator administrator = administratorRepository.findByUserAccountId(userAccountId).orElse(null);

        if (administrator == null) {
            return;
        }

        // limpa os dados pessoais
        clearPersonalDataByType(administrator, Administrator.class);

        administrator.setStatus(GeneralStatus.INACTIVE);

        administratorRepository.save(administrator);
    }

    private void clearUnassignedAccounts(UserAccount account) {
        // verifica em todas as entidades elegíveis pois com o perfil unassigned pode ser qualquer uma
        Optional<Student> studentOpt = studentRepository.findByUserAccountId(account.getId());
        studentOpt.ifPresent(student -> clearPersonalDataByType(student, Student.class));

        Optional<Driver> driverOpt = driverRepository.findByUserAccountId(account.getId());
        driverOpt.ifPresent(driver -> clearPersonalDataByType(driver, Driver.class));

        Optional<ResponsibleAdult> responsibleOpt = responsibleAdultRepository.findByUserAccountId(account.getId());
        responsibleOpt.ifPresent(responsible -> clearPersonalDataByType(responsible, ResponsibleAdult.class));
    }

    private void deleteAccount(UserAccount account) {
        /*
        * apaga a conta e suas linhas dependentes
        * */
        Instant removedAt = customerTimeService.instant();

        pushNotificationDeviceTokenRepository.deleteAllByUserAccountId(account.getId());

        eventPublisher.publishEvent(new UnassignedAccountRemovedEvent(account.getId(), removedAt));

        userAccountRepository.delete(account);

        // logging de auditoria
        auditing.registerAccountRemovalAudit(account.getId(), AuditAction.DELETED, AuditReason.INACTIVITY, removedAt);
    }

    // limpa os dados pessoais das entidades
    private <T> void clearPersonalDataByType(T entity, Class<T> type) {
        if (type.equals(Student.class)) {
            Student student = (Student) entity;

            student.setName("Usuário");
            student.setLastName("Removido");

            student.setCpf(null);
            student.setTelephone(null);
            student.setBirthdate(keepOnlyYear(student.getBirthdate()));
            student.setAddress(null);
        }

        if (type.equals(Driver.class)) {
            Driver driver = (Driver) entity;

            driver.setName("Usuário");
            driver.setLastName("Removido");

            driver.setCpf(null);
            driver.setTelephone(null);
            driver.setBirthdate(keepOnlyYear(driver.getBirthdate()));
            driver.setAddress(null);
        }

        if (type.equals(ResponsibleAdult.class)) {
            ResponsibleAdult responsibleAdult = (ResponsibleAdult) entity;

            responsibleAdult.setName("Usuário");
            responsibleAdult.setLastName("Removido");

            responsibleAdult.setCpf(null);
            responsibleAdult.setTelephone(null);
            responsibleAdult.setBirthdate(keepOnlyYear(responsibleAdult.getBirthdate()));
            responsibleAdult.setAddress(null);
        }
    }

    // formata a data do user para guardar somente o ano
    private LocalDate keepOnlyYear(LocalDate birthdate) {
        int year = birthdate.getYear();

        return LocalDate.of(year, 1, 1);
    }

    private String generateRandomEncodedToken() {
        SecureRandom random = new SecureRandom();

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);

        String randomToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        return passwordEncoder.encode(randomToken);
    }
}

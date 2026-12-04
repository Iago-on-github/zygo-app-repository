package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.ResponsibleLinkChangedEvent;
import com.travel_system.backend_app.events.StatusCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.exceptions.MinorStudentResponsibleAdultTransferRequiredException;
import com.travel_system.backend_app.exceptions.ResourceInUseException;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.Period;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/*
* cuida das validações p/ deleções de conta (anonimações) pedidas pelo próprio usuário
*
* implementa a base genérica que todas as entidades seguirão para a desativação. Ao implementar, cada service específico cuida das regras customizadas
* que podem impedir a desativação.
* */

/*
 * os tópicos que envolvem documentos e aprovações no geral não são necessários validar pois, apesar do registro não sumir do banco, seus dados
 * essenciais são deletados, ou seja, as consultas até podem achar pelo ID mas os parâmetros não existirão mais
 *
 * */

@Service
public class AccountDeletionService {

    private final UserAccountRepository userAccountRepository;
    private final TravelRepository travelRepository;
    private final CustomerRepository customerRepository;

    private final StudentRepository studentRepository;
    private final DriverRepository driverRepository;
    private final ResponsibleAdultRepository responsibleAdultRepository;
    private final AdministratorRepository administratorRepository;

    private final AccountAnonymizationService accountAnonymizationService;
    private final SetupAuthenticationService setupAuthenticationService;
    private final CustomerTimeService customerTimeService;

    private final ApplicationEventPublisher eventPublisher;

    private static final List<TravelStatus> BLOCKING_STATUSES = List.of(TravelStatus.PENDING, TravelStatus.TRAVELLING, TravelStatus.SCHEDULED);

    public AccountDeletionService(UserAccountRepository userAccountRepository, CustomerRepository customerRepository, StudentRepository studentRepository, TravelRepository travelRepository, DriverRepository driverRepository, ResponsibleAdultRepository responsibleAdultRepository, AdministratorRepository administratorRepository, AccountAnonymizationService accountAnonymizationService, SetupAuthenticationService setupAuthenticationService, CustomerTimeService customerTimeService, ApplicationEventPublisher eventPublisher) {
        this.userAccountRepository = userAccountRepository;
        this.customerRepository = customerRepository;
        this.studentRepository = studentRepository;
        this.travelRepository = travelRepository;
        this.driverRepository = driverRepository;
        this.responsibleAdultRepository = responsibleAdultRepository;
        this.administratorRepository = administratorRepository;
        this.accountAnonymizationService = accountAnonymizationService;
        this.setupAuthenticationService = setupAuthenticationService;
        this.customerTimeService = customerTimeService;
        this.eventPublisher = eventPublisher;
    }

    public void deleteMyself(UUID userAccountId) {
        UserAccount userAccount = userAccountRepository.findById(userAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        // pede a senha novamente
        setupAuthenticationService.consumeSensitiveOperationPermission(userAccount.getEmail(), SensitiveOperationType.DELETE_DOMAIN_ACCOUNT);

        // aplica as regras
        applyRules(userAccount.getId(), userAccount.getUserAccountType());

        // chama o serviço que cuida da anonimação
        accountAnonymizationService.anonymizeAccount(userAccount, AuditReason.USER_REQUEST);
    }

    private void applyRules(UUID userAccountId, UserAccountType type) {
        switch (type) {
            case STUDENT -> applyStudentRules(userAccountId);
            case DRIVER -> applyDriverRules(userAccountId);
            case RESPONSIBLE_ADULT -> applyResponsibleAdultRules(userAccountId);
            case ADMINISTRATOR -> applyAdministratorRules(userAccountId);
            case UNASSIGNED -> applyUnassignedRules(userAccountId);
        }
    }

    private void applyUnassignedRules(UUID userAccountId) {
        // sem regras
    }

    private void applyAdministratorRules(UUID userAccountId) {
        administratorRepository.findByUserAccountId(userAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        if (administratorRepository.countActiveAdministrators(GeneralStatus.ACTIVE) <= 1) {
            throw new DomainValidationException("Você é o único Administrador ativo no espaço, não é possível prosseguir");
        }
    }

    private void applyResponsibleAdultRules(UUID userAccountId) {
        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByUserAccountId(userAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        LocalDate today = customerTimeService.today();

        /*
        * se o responsável tiver ao menos um menor de idade vinculado e o customer exigir o vínculo não permite a ação,
        * solicitando que haja uma transferência para outro responsável
        * */

        boolean requireResponsibleForMinors = customerRepository.findRequireResponsibleForMinorById(responsibleAdult.getCustomerId());

        boolean hasMinorStudent = responsibleAdult.getStudents().stream()
                .map(Student::getBirthdate)
                .anyMatch(birthdate -> birthdate == null || Period.between(birthdate, today).getYears() < 18 && requireResponsibleForMinors);

        if (hasMinorStudent) {
            throw new MinorStudentResponsibleAdultTransferRequiredException("Existem alunos menores de idade vinculados a você. Peça ao administrador para indicar outro responsável antes de sair.");
        }
    }

    private void applyDriverRules(UUID userAccountId) {
        Driver driver = driverRepository.findByUserAccountId(userAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        // o motorista não pode ter vínculo ativo com uma viagem no momento
        if (travelRepository.existsByDriverIdAndTravelStatusIn(driver.getId(), BLOCKING_STATUSES)) {
            throw new ResourceInUseException("Não é possível prosseguir: você possui viagem agendada, pendente ou em andamento.");
        }
    }

    private void applyStudentRules(UUID userAccountId) {
        Student student = studentRepository.findByUserAccountId(userAccountId)
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        // o estudante não pode ter um vínculo ativo com a viagem no momento
        if (travelRepository.existsByStudentIdAndStatusIn(student.getId(), BLOCKING_STATUSES)) {
            throw new ResourceInUseException("Não é possível prosseguir: você possui viagem agendada, pendente ou em andamento.");
        }

    }

}

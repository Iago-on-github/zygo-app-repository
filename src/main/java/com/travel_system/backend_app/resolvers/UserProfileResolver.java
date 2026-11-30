package com.travel_system.backend_app.resolvers;

import com.travel_system.backend_app.exceptions.CustomerMismatchException;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.DocumentNotFoundException;
import com.travel_system.backend_app.exceptions.MinorStudentNotAllowedException;
import com.travel_system.backend_app.infrastructure.BaseTenantEntity;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.ProfileRef;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.OwnerType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.*;
import com.travel_system.backend_app.service.CustomerTimeService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

/*
* operações com base na decisão do tipo de accountUser
* */

@Service
public class UserProfileResolver {

    private final UserAccountRepository userAccountRepository;
    private final StudentRepository studentRepository;
    private final DriverRepository driverRepository;
    private final AdministratorRepository administratorRepository;
    private final ResponsibleAdultRepository responsibleAdultRepository;
    private final DocumentRepository documentRepository;

    private final CustomerTimeService customerTimeService;

    public UserProfileResolver(UserAccountRepository userAccountRepository, StudentRepository studentRepository, DriverRepository driverRepository, AdministratorRepository administratorRepository, ResponsibleAdultRepository responsibleAdultRepository, DocumentRepository documentRepository, CustomerTimeService customerTimeService) {
        this.userAccountRepository = userAccountRepository;
        this.studentRepository = studentRepository;
        this.driverRepository = driverRepository;
        this.administratorRepository = administratorRepository;
        this.responsibleAdultRepository = responsibleAdultRepository;
        this.documentRepository = documentRepository;
        this.customerTimeService = customerTimeService;
    }

    public UUID resolveCustomerId(UserAccount userAccount) {
        if (userAccount == null) {
            throw new IllegalArgumentException("UserAccount não pode ser null");
        }

        if (userAccount.getUserAccountType() == null) {
            throw new IllegalStateException("UserAccount " + userAccount.getId() + " não possui UserAccountType");
        }

        return switch (userAccount.getUserAccountType()) {
            case STUDENT -> studentRepository.findByUserAccountId(userAccount.getId())
                    .map(Student::getCustomerId)
                    .orElseThrow(() -> new IllegalStateException("UserAccount do tipo STUDENT não possui perfil Student associado"));

            case DRIVER -> driverRepository.findByUserAccountId(userAccount.getId())
                    .map(Driver::getCustomerId)
                    .orElseThrow(() -> new IllegalStateException("UserAccount do tipo DRIVER não possui perfil Driver associado"));

            case ADMINISTRATOR -> administratorRepository.findByUserAccountId(userAccount.getId())
                    .map(Administrator::getCustomerId)
                    .orElseThrow(() -> new IllegalStateException("UserAccount do tipo ADMINISTRATOR não possui perfil Administrator associado"));

            case RESPONSIBLE_ADULT -> responsibleAdultRepository.findByUserAccountId(userAccount.getId())
                    .map(ResponsibleAdult::getCustomerId)
                    .orElseThrow(() -> new IllegalStateException("UserAccount do tipo RESPONSIBLE_ADULT não possui perfil ResponsibleAdult associado"));

            case PLATFORM_ADMINISTRATOR -> null;

            // caso o usuário global seja "unassigned", retorna null
            case UNASSIGNED -> null;
        };
    }

    // verifica se a conta é admin e se os customers batem
    public UUID resolveAdminForDocuments(UUID documentId) {
        UUID customerId = getCurrentTenant();

        if (customerId == null) {
            throw new CustomerNotFoundException("Customer não encontrado");
        }

        Administrator administrator = administratorRepository.findByEmail(getAuthenticatedUserEmail())
                .orElseThrow(() -> new AccessDeniedException("Usuário não é um Adminstrator"));

        Document document = documentRepository.findById(documentId)
                .orElseThrow(() -> new DocumentNotFoundException("Documento não encontrado"));

        if (!document.getCustomerId().equals(administrator.getCustomerId())) {
            throw new CustomerMismatchException("O documento não pertence ao mesmo espaço do Administrador");
        }

        return administrator.getId();
    }

    // aluno maior ou motorista agindo sobre os próprios dados
    public OwnerBuilt resolveSelf() {
        UserAccount account = userAccountRepository.findUserByEmail(getAuthenticatedUserEmail());

        if (account == null) {
            throw new AccessDeniedException("Conta não encontrada");
        }

        return switch (account.getUserAccountType()) {
            case STUDENT -> {
                Student student = studentRepository.findByUserAccountId(account.getId())
                        .orElseThrow(() -> new EntityNotFoundException("Student não encontrado"));

                if (isMinor(student.getBirthdate())) {
                    throw new MinorStudentNotAllowedException("Estudantes menores de idade não podem realizar essa ação, apenas seus responsáveis");
                }
                yield new OwnerBuilt(OwnerType.STUDENT, student.getId());
            }
            case DRIVER -> driverRepository.findByUserAccountId(account.getId())
                    .map(d -> new OwnerBuilt(OwnerType.DRIVER, d.getId()))
                    .orElseThrow(() -> new EntityNotFoundException("Driver não encontrado"));
            default -> throw new AccessDeniedException("Tipo de conta não permitido para essa ação");
        };
    }

    // responsável agindo por um aluno menor vinculado a ele
    public OwnerBuilt resolveForResponsible(UUID studentId) {
        UserAccount account = userAccountRepository.findUserByEmail(getAuthenticatedUserEmail());

        if (account == null) {
            throw new AccessDeniedException("Conta não encontrada");
        }

        if (account.getUserAccountType() != UserAccountType.RESPONSIBLE_ADULT) {
            throw new AccessDeniedException("Apenas responsáveis podem realizar essa ação");
        }

        Student student = studentRepository.findLinkedToResponsible(studentId, account.getId())
                .orElseThrow(() -> new EntityNotFoundException("Estudante não encontrado"));

        if (!isMinor(student.getBirthdate())) {
            throw new EntityNotFoundException("Estudante menor de idade não encontrado");
        }

        return new OwnerBuilt(OwnerType.STUDENT, student.getId());
    }

    // devolve um mapa id do perfil → nome completo (ids de alunos e motoristas nunca coincidem)
    public Map<UUID, String> resolveNames(Collection<UUID> studentIds, Collection<UUID> driverIds) {
        Map<UUID, String> names = new HashMap<>();

        if (!studentIds.isEmpty()) {
            studentRepository.findAllById(studentIds)
                    .forEach(student -> names.put(student.getId(), fullName(student.getName(), student.getLastName())));
        }

        if (!driverIds.isEmpty()) {
            driverRepository.findAllById(driverIds)
                    .forEach(driver -> names.put(driver.getId(), fullName(driver.getName(), driver.getLastName())));
        }

        return names;
    }

    // monta projeção para retornar o id da conta e o seu customer
    public Optional<ProfileRef> resolveEligibleEntitiesForRestriction(UserAccount userAccount) {
        if (userAccount == null) {
            return Optional.empty();
        }

        switch (userAccount.getUserAccountType()) {
            case DRIVER -> {
                return driverRepository.findProfileRefByUserId(userAccount.getId());
            }

            case STUDENT -> {
                return studentRepository.findProfileRefByUserId(userAccount.getId());
            }

            case RESPONSIBLE_ADULT -> {
                return responsibleAdultRepository.findProfileRefByUserId(userAccount.getId());
            }
        }
        // caso não seja elegível só retorna empty
        return Optional.empty();
    }

    public String getOwnerEmail(OwnerBuilt ownerBuilt) {
        if (ownerBuilt.type() == OwnerType.STUDENT) {
            return studentRepository.findEmailById(ownerBuilt.id());
        }

        return driverRepository.findEmailById(ownerBuilt.id());
    }

    private String fullName(String name, String lastName) {
        return Stream.of(name, lastName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
    }

    public boolean isMinor(LocalDate d1) {
        return Period.between(d1, customerTimeService.today()).getYears() < 18;
    }

}

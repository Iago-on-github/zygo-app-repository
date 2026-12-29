package com.travel_system.backend_app.service.strategies.leave_customer;

import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.events.ResponsibleLinkChangedEvent;
import com.travel_system.backend_app.exceptions.MinorStudentResponsibleAdultTransferRequiredException;
import com.travel_system.backend_app.interfaces.LeaveCustomerStrategy;
import com.travel_system.backend_app.model.ResponsibleAdult;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.ResponsibleAdultRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Component
public class ResponsibleAdultLeaveCustomerStrategy implements LeaveCustomerStrategy {

    private final ResponsibleAdultRepository responsibleAdultRepository;
    private final CustomerRepository customerRepository;

    private final CustomerTimeService customerTimeService;

    private final ApplicationEventPublisher eventPublisher;

    public ResponsibleAdultLeaveCustomerStrategy(ResponsibleAdultRepository responsibleAdultRepository, CustomerRepository customerRepository, CustomerTimeService customerTimeService, ApplicationEventPublisher eventPublisher) {
        this.responsibleAdultRepository = responsibleAdultRepository;
        this.customerRepository = customerRepository;
        this.customerTimeService = customerTimeService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public boolean supports(UserAccountType type) {
        return type == UserAccountType.RESPONSIBLE_ADULT;
    }

    @Override
    public void validateLeave(UserAccount account) {
        ResponsibleAdult responsible = findResponsible(account.getEmail());

        LocalDate today = customerTimeService.today();

        boolean requireResponsibleForMinors = customerRepository.findRequireResponsibleForMinorById(responsible.getCustomerId());

        // se tiver alunos menores de idade e o customer exigir vinculo lança exception
        boolean hasMinorStudent = responsible.getStudents().stream()
                .map(Student::getBirthdate)
                .anyMatch(birthdate -> birthdate == null || Period.between(birthdate, today).getYears() < 18 && requireResponsibleForMinors);

        if (hasMinorStudent) {
            throw new MinorStudentResponsibleAdultTransferRequiredException("Existem alunos menores de idade vinculados a você. Peça ao administrador para indicar outro responsável antes de sair.");
        }
    }

    @Override
    public void unlinkFromCustomer(UserAccount account) {
        ResponsibleAdult responsible = findResponsible(account.getEmail());

        // remove vínculo do aluno
        for (Student student : responsible.getStudents()) {
            student.setResponsibleAdult(null);
            student.setStudentRelationshipType(null);

            student.setResponsibleAdult(null);
            student.setWithoutResponsibleSince(LocalDate.now());

            // publica evento para limpeza de cache remanescente do serviço de restrições
            eventPublisher.publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));
        }

        responsible.getStudents().clear();

        responsible.setUserAccount(null);
        responsible.setStatus(GeneralStatus.INACTIVE);
        responsible.setLeftAt(customerTimeService.instant());

        // dados pessoais (alguns ficam para histórico)
        responsible.setCpf(null);
        responsible.setTelephone(null);
        responsible.setBirthdate(null);
        responsible.setAddress(null);

        // publica evento para limpar cache de restrições
        eventPublisher.publishEvent(new ClearRestrictionCacheEvent(account.getId()));
    }

    private ResponsibleAdult findResponsible(String email) {
        return responsibleAdultRepository.findByEmail(email).orElseThrow(() -> new AccessDeniedException("Responsible não encontrado pelo email: " + email));
    }
}

package com.travel_system.backend_app.service.strategies.leave_customer;

import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.events.StatusCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.ResourceInUseException;
import com.travel_system.backend_app.interfaces.LeaveCustomerStrategy;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.OwnerType;
import com.travel_system.backend_app.model.enums.TravelStatus;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.repository.StudentRouteStopAssignmentRepository;
import com.travel_system.backend_app.repository.TravelRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.HealthDataCleanupService;
import com.travel_system.backend_app.service.RegistrationDataCleanupService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Component
public class StudentLeaveCustomerStrategy implements LeaveCustomerStrategy {

    private final StudentRepository studentRepository;
    private final TravelRepository travelRepository;
    private final StudentRouteStopAssignmentRepository routeStopAssignmentRepository;

    private final CustomerTimeService customerTimeService;
    private final RegistrationDataCleanupService registrationDataCleanupService;
    private final HealthDataCleanupService healthDataCleanupService;

    private final ApplicationEventPublisher eventPublisher;

    private static final List<TravelStatus> BLOCKING_STATUSES = List.of(TravelStatus.SCHEDULED, TravelStatus.PENDING, TravelStatus.TRAVELLING);

    public StudentLeaveCustomerStrategy(StudentRepository studentRepository, TravelRepository travelRepository, StudentRouteStopAssignmentRepository routeStopAssignmentRepository, CustomerTimeService customerTimeService, RegistrationDataCleanupService registrationDataCleanupService, HealthDataCleanupService healthDataCleanupService, ApplicationEventPublisher eventPublisher) {
        this.studentRepository = studentRepository;
        this.travelRepository = travelRepository;
        this.routeStopAssignmentRepository = routeStopAssignmentRepository;
        this.customerTimeService = customerTimeService;
        this.registrationDataCleanupService = registrationDataCleanupService;
        this.healthDataCleanupService = healthDataCleanupService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public boolean supports(UserAccountType type) {
        return type == UserAccountType.STUDENT;
    }

    @Override
    public void validateLeave(UserAccount account) {
        Student student = findStudent(account.getEmail());

        // se o estudante estiver em uma viagem não deixa desativar
        if (travelRepository.existsByStudentIdAndStatusIn(student.getId(), BLOCKING_STATUSES)) {
            throw new ResourceInUseException("Não é possível sair do espaço: você possui viagem agendada, pendente ou em andamento.");
        }
    }

    @Override
    public void unlinkFromCustomer(UserAccount account) {
        Student student = findStudent(account.getEmail());

        // apaga os docs
        healthDataCleanupService.deleteAllByOwner(new OwnerBuilt(OwnerType.STUDENT, student.getId()));
        registrationDataCleanupService.deleteAllByOwner(new OwnerBuilt(OwnerType.STUDENT, student.getId()));

        student.setUserAccount(null);
        student.setStatus(GeneralStatus.INACTIVE);
        student.setLeftAt(customerTimeService.instant());

        // remove os dados de rotas
        routeStopAssignmentRepository.deleteAllByStudentId(student.getId());
        student.getStudentShift().clear();
        student.setResponsibleAdult(null);

        // matrículas
        student.getEnrollments().clear();

        // demais dados pessoais (preseva nome para histórico)
        student.setTelephone(null);
        student.setCpf(null);
        student.setBirthdate(null);
        student.setAddress(null);

        // publica evento para limpar cache remanescente de registro
        eventPublisher.publishEvent(new StatusCacheInvalidationEvent(student.getCustomerId(), new OwnerBuilt(OwnerType.STUDENT, student.getId())));

        // publica evento para limpar cache de restrições
        eventPublisher.publishEvent(new ClearRestrictionCacheEvent(account.getId()));
    }

    private Student findStudent(String email) {
        return studentRepository.findByEmail((email)).orElseThrow(() -> new AccessDeniedException("Student não encontrado pelo email: " + email));
    }
}

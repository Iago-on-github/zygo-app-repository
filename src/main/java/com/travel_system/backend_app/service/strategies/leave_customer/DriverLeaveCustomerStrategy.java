package com.travel_system.backend_app.service.strategies.leave_customer;

import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.events.StatusCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.ResourceInUseException;
import com.travel_system.backend_app.interfaces.LeaveCustomerStrategy;
import com.travel_system.backend_app.model.Cnh;
import com.travel_system.backend_app.model.Driver;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.CnhRepository;
import com.travel_system.backend_app.repository.DriverRepository;
import com.travel_system.backend_app.repository.TravelRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.HealthDataCleanupService;
import com.travel_system.backend_app.service.RegistrationDataCleanupService;
import com.travel_system.backend_app.service.SetupAuthenticationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class DriverLeaveCustomerStrategy implements LeaveCustomerStrategy {

    private final DriverRepository driverRepository;
    private final TravelRepository travelRepository;
    private final CnhRepository cnhRepository;

    private final CustomerTimeService customerTimeService;
    private final RegistrationDataCleanupService registrationDataCleanupService;
    private final HealthDataCleanupService healthDataCleanupService;

    private final ApplicationEventPublisher eventPublisher;

    private static final List<TravelStatus> BLOCKING_STATUSES = List.of(TravelStatus.SCHEDULED, TravelStatus.PENDING, TravelStatus.TRAVELLING);

    public DriverLeaveCustomerStrategy(DriverRepository driverRepository, SetupAuthenticationService setupAuthenticationService, TravelRepository travelRepository, CnhRepository cnhRepository, CustomerTimeService customerTimeService, RegistrationDataCleanupService registrationDataCleanupService, HealthDataCleanupService healthDataCleanupService, ApplicationEventPublisher eventPublisher) {
        this.driverRepository = driverRepository;
        this.travelRepository = travelRepository;
        this.cnhRepository = cnhRepository;
        this.customerTimeService = customerTimeService;
        this.registrationDataCleanupService = registrationDataCleanupService;
        this.healthDataCleanupService = healthDataCleanupService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public boolean supports(UserAccountType type) {
        return type == UserAccountType.DRIVER;
    }

    @Override
    public void validateLeave(UserAccount account) {
        Driver driver = findDriver(account.getEmail());

        if (travelRepository.existsByDriverIdAndTravelStatusIn(driver.getId(), BLOCKING_STATUSES)) {
            throw new ResourceInUseException("Não é possível sair do espaço: você possui viagem agendada, pendente ou em andamento.");
        }
    }

    @Override
    public void unlinkFromCustomer(UserAccount account) {
        Driver driver = findDriver(account.getEmail());
        Cnh cnh = driver.getCnh();

        healthDataCleanupService.deleteAllByOwner(new OwnerBuilt(OwnerType.DRIVER, driver.getId()));
        registrationDataCleanupService.deleteAllByOwner(new OwnerBuilt(OwnerType.DRIVER, driver.getId()));

        driver.setUserAccount(null);
        driver.setStatus(GeneralStatus.INACTIVE);
        driver.setLeftAt(customerTimeService.instant());

        // dados pessoais saem (nome, sobrenome e foto ficam p/ o histórico)
        driver.setTelephone(null);
        driver.setCpf(null);
        driver.setBirthdate(null);
        driver.setAddress(null);
        driver.setCnh(null);

        if (cnh != null) {
            cnhRepository.delete(cnh);
        }

        // publica evento para limpar cache remanescente de registro
        eventPublisher.publishEvent(new StatusCacheInvalidationEvent(driver.getCustomerId(), new OwnerBuilt(OwnerType.DRIVER, driver.getId())));

        // publica evento para limpar cache de restrições
        eventPublisher.publishEvent(new ClearRestrictionCacheEvent(account.getId()));

    }

    private Driver findDriver(String email) {
        return driverRepository.findByEmail(email).orElseThrow(() -> new AccessDeniedException("Motorista não encontrado pelo email: " + email));
    }
}

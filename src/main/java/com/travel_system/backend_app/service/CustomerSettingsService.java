package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.CustomerSettingsCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.CustomerInactiveException;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.CustomerNotificationLogicException;
import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.CustomerRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerHolidayResponseMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.events.CustomerTimeZoneCacheInvalidationEvent;
import com.travel_system.backend_app.model.dtos.request.CustomerContactUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerRegistrationNotificationSettingsDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerSettingsUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.TimeZoneUpdateDTO;
import com.travel_system.backend_app.model.dtos.response.*;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Service
public class CustomerSettingsService {
    private final Logger log = LoggerFactory.getLogger(CustomerSettingsService.class);

    private final CustomerRepository customerRepository;
    private final AdministratorRepository administratorRepository;
    private final StandardRouteRepository standardRouteRepository;
    private final S3StorageService storageService;
    private final CustomerHolidayRepository customerHolidayRepository;
    private final CustomerTermRepository customerTermRepository;

    private final CustomerTimeService customerTimeService;
    private final AdministratorService administratorService;
    private final DriverService driverService;
    private final StudentService studentService;

    private final CustomerRequestMapper customerRequestMapper;
    private final CustomerResponseMapper customerResponseMapper;

    private final ApplicationEventPublisher eventPublisher;

    public CustomerSettingsService(CustomerRepository customerRepository, AdministratorRepository administratorRepository, StandardRouteRepository standardRouteRepository, S3StorageService storageService, CustomerHolidayRepository customerHolidayRepository, CustomerTermRepository customerTermRepository, CustomerTimeService customerTimeService, AdministratorService administratorService, DriverService driverService, StudentService studentService, CustomerRequestMapper customerRequestMapper, CustomerResponseMapper customerResponseMapper, ApplicationEventPublisher eventPublisher) {
        this.customerRepository = customerRepository;
        this.administratorRepository = administratorRepository;
        this.standardRouteRepository = standardRouteRepository;
        this.storageService = storageService;
        this.customerHolidayRepository = customerHolidayRepository;
        this.customerTermRepository = customerTermRepository;
        this.customerTimeService = customerTimeService;
        this.administratorService = administratorService;
        this.driverService = driverService;
        this.studentService = studentService;
        this.customerRequestMapper = customerRequestMapper;
        this.customerResponseMapper = customerResponseMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public CustomerSettingsResponseDTO getMyCustomer() {
        Customer customer = findCustomerByLoggedAdmin();

        return customerResponseMapper.toSettingsDTO(customer);
    }

    @Transactional(readOnly = true)
    public CustomerPlanResponseDTO getPlanUsage() {
        Customer customer = findCustomerByLoggedAdmin();
        CustomerPlan plan = customer.getPlan();

        long adminsCount = administratorService.countAdministratorInThisCustomer(customer.getId());
        long driversCount = driverService.countDriversInThisCustomer(customer.getId());
        long studentsCount = studentService.countStudentsInThisCustomer(customer.getId());

        CustomerPlanUsageResponseDTO planUsage = new CustomerPlanUsageResponseDTO(adminsCount, driversCount, studentsCount);

        return new CustomerPlanResponseDTO(plan, plan.getMaxAdministrators(), plan.getMaxDrivers(), plan.getMaxStudents(), planUsage);
    }

    /*
    * provê aos users informações sobre o customer, como:
    * calendários, rotas e períodos
    * */
    @Transactional(readOnly = true)
    public CustomerInfoResponseDTO getCustomerInfo() {
        UUID customerId = TenantContext.getCurrentTenant();

        if (customerId == null) {
            throw new IllegalStateException("Usuário sem Customer vinculado");
        }

        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.INACTIVE) {
            throw new CustomerInactiveException("Não é possível realizar essa operação pois o customer está inativo no sistema");
        }

        // pega as rotas ativas com suas respectivas paradas em ordem
        List<CustomerInfoResponseDTO.StandardRouteDTO> standardRoutes = standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE).stream()
                .map(this::toStandardRouteDTO).toList();

        LocalDate today = today();

        // pega os próximos 30 dias de feriados e período atual
        List<CustomerHoliday> upcomingHolidays = customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30));

        CustomerTerm currentTerm = customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)
                .orElse(null);

        return new CustomerInfoResponseDTO(
                customer.getName(),
                storageService.getPublicUrl(customer.getLogoUrl()),
                customer.getCity().getName(),
                customer.getContactEmail(),
                customer.getContactTelephone(),
                toAddressDTO(customer.getAddress()),
                customer.getShifts(),
                customer.getOperatingDays(),
                customer.getTimeZone(),
                standardRoutes,

                resolveOperatingStatus(customer, currentTerm, upcomingHolidays),

                currentTerm == null ? null : new CustomerInfoResponseDTO.TermDTO(currentTerm.getName(), currentTerm.getStartTerm(), currentTerm.getEndTerm()),

                upcomingHolidays.stream().map(h -> new CustomerInfoResponseDTO.HolidayDTO(h.getDate(), h.getDescription(), h.getShifts()))
                        .toList()
        );

    }

    /*
    * faz o cadastro obrigatório do timezone, se nao, roda de forma padrão como America/Sao_Paulo
    * */
    @Transactional
    public void updateTimeZone(TimeZoneUpdateDTO dto) {
        Customer customer = findCustomerByLoggedAdmin();

        customer.setTimeZone(dto.timeZone());
        customer.setTimeZoneConfirmed(true);

        // publica evento p/ limpar cache pós commit
        eventPublisher.publishEvent(new CustomerTimeZoneCacheInvalidationEvent(customer.getId()));
    }

    @Transactional
    public CustomerSettingsResponseDTO updateMyContact(CustomerContactUpdateDTO dto) {
        Customer customer = findCustomerByLoggedAdmin();

        // verificação de duplicidade global ignorando o customer atual
        if (dto.contactEmail() != null && !dto.contactEmail().isBlank()) {
            String normalizeEmail = normalizeEmail(dto.contactEmail());

            if (!normalizeEmail.equals(customer.getContactEmail())) {
                if (customerRepository.existsByContactEmailIgnoringTenant(normalizeEmail)) {
                    throw new DuplicateResourceException("Esse email já está em uso no sistema");
                }
            }

            customer.setContactEmail(normalizeEmail);
        }

        if (dto.contactTelephone() != null && !dto.contactTelephone().isBlank()) {
            String normalizeTelephone = normalizeTelephone(dto.contactTelephone());

            if (!normalizeTelephone.equals(customer.getContactTelephone())) {
                if (customerRepository.existsByContactTelephoneIgnoringTenant(normalizeTelephone)) {
                    throw new DuplicateResourceException("Esse telefone já está em uso no sistema");
                }
            }

            customer.setContactTelephone(normalizeTelephone);
        }

        return customerResponseMapper.toSettingsDTO(customerRepository.save(customer));
    }

    @Transactional
    public CustomerSettingsResponseDTO updateMySettings(CustomerSettingsUpdateDTO dto) {
        Customer customer = findCustomerByLoggedAdmin();

        if (dto.customerOptionalFunctionalities() != null) {

            Boolean healthDeclarationRequestEnabled = dto.customerOptionalFunctionalities().healthDeclarationRequestEnabled();

            if (healthDeclarationRequestEnabled != null) {
                customer.setHealthDeclarationRequestEnabled(dto.customerOptionalFunctionalities().healthDeclarationRequestEnabled());
            }

            Boolean requireResponsibleForMinors = dto.customerOptionalFunctionalities().requireResponsibleForMinor();

            // requerimento de responsáves p/ estudantes menores
            if (requireResponsibleForMinors != null) {
                // desligado -> ligado grava a data de ativação c/ o prazo recomeçando do zero
                if (requireResponsibleForMinors && !customer.isRequireResponsibleForMinor()) {
                    customer.setRequireResponsibleForMinor(true);
                    customer.setRequireResponsibleForMinorSince(customerTimeService.today(customer.getId()));
                }

                // ligado -> desligado remove a data
                if (!requireResponsibleForMinors && customer.isRequireResponsibleForMinor()) {
                    customer.setRequireResponsibleForMinor(false);
                    customer.setRequireResponsibleForMinorSince(null);
                }
            }

            if (dto.customerOptionalFunctionalities().registrationNotificationSettings() != null) {
                // aqui é apenas setar o valor que chega, nunca pode ser nulo por ser int e tem um valor padrão de caso não inserido
                CustomerRegistrationNotificationSettingsDTO registrationNotification = dto.customerOptionalFunctionalities().registrationNotificationSettings();

                // valida se o período das notificaçoes faz sentido
                validateRegistrationDaysValues(registrationNotification.registrationBlockWarningDays(), registrationNotification.registrationGracePeriodDays());

                customer.setRegistrationBlockWarningDays(registrationNotification.registrationBlockWarningDays());
                customer.setRegistrationRenewalWindowDays(registrationNotification.registrationRenewalWindowDays());
                customer.setRegistrationGracePeriodDays(registrationNotification.registrationGracePeriodDays());
            }
        }

        customerRequestMapper.updateSettingsFromDTO(dto, customer);

        Customer savedCustomer = customerRepository.save(customer);

        // publica evento para limpar cache remanescente do customer para a parte de registros
        // a carência e a janela podem ter mudado, sempre garante que o cache esteja limpo caso aconteça
        eventPublisher.publishEvent(new CustomerSettingsCacheInvalidationEvent(customer.getId()));

        return customerResponseMapper.toSettingsDTO(savedCustomer);
    }

    /*
    * valida de forma lógica se os perídos não são anulados entre si
    * */
    private void validateRegistrationDaysValues(int blockWarningDays, int gracePeriodDays) {
        // o aviso de bloqueio precisa ser MENOR do que a carência
        if (blockWarningDays >= gracePeriodDays) {
            throw new CustomerNotificationLogicException("O aviso de bloqueio precisa ser menor do que o aviso de carência");
        }
    }

    private Customer findCustomerByLoggedAdmin() {
        Administrator administrator = administratorRepository.findByEmail(getAuthenticatedUserEmail())
                .orElseThrow(() -> new AccessDeniedException("Administrador não encontrado"));

        return customerRepository.findById(administrator.getCustomerId())
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));
    }

    // rota padrão e pontos de parada
    private CustomerInfoResponseDTO.StandardRouteDTO toStandardRouteDTO(StandardRoute standardRoute) {
        List<CustomerInfoResponseDTO.RouteStopDTO> routeStops = standardRoute.getRouteStopAssignments().stream()
                .sorted(Comparator.comparing(RouteStopAssignment::getTravelDirection)
                        .thenComparingInt(RouteStopAssignment::getSequence))
                .map(assignment -> {
                    RouteStop stop = assignment.getRouteStop();
                    return new CustomerInfoResponseDTO.RouteStopDTO(
                            stop.getName(),
                            stop.getDescription(),
                            stop.getLatitude(),
                            stop.getLongitude(),
                            assignment.getTravelDirection(),
                            assignment.getSequence(),
                            assignment.isOptionalSpot()
                    );
                }).toList();

        return new CustomerInfoResponseDTO.StandardRouteDTO(
                standardRoute.getRouteName(),
                standardRoute.getRouteDescription(),
                standardRoute.getTravelPeriods(),
                routeStops);
    }

    // período letivo, dia da semana e feriado
    private CustomerInfoResponseDTO.OperatingStatusDTO resolveOperatingStatus(Customer customer, CustomerTerm currentTerm, List<CustomerHoliday> upcomingHolidays) {
        if (currentTerm == null) {
            return new CustomerInfoResponseDTO.OperatingStatusDTO(today(), false, "Fora do período letivo");
        }
        if (!customer.getOperatingDays().contains(today().getDayOfWeek())) {
            return new CustomerInfoResponseDTO.OperatingStatusDTO(today(), false, "Sem transporte neste dia da semana");
        }

        // pega o feriado de hoje
        Optional<CustomerHoliday> holidayToday = upcomingHolidays.stream().filter(h -> h.getDate().equals(today())).findFirst();

        if (holidayToday.isPresent()) {
            CustomerHoliday holiday = holidayToday.get();

            // se nao consta turnos, considera como o dia inteiro e com turnos só esses turnos ficam sem transporte
            if (holiday.getShifts().isEmpty()) {
                return new CustomerInfoResponseDTO.OperatingStatusDTO(today(), false, holiday.getDescription());
            }

            return new CustomerInfoResponseDTO.OperatingStatusDTO(today(), true, "Sem transporte nos turnos " + holiday.getShifts() + ": " + holiday.getDescription());
        }

        return new CustomerInfoResponseDTO.OperatingStatusDTO(today(), true, null);
    }

    private AddressResponseDTO toAddressDTO(Address address) {
        if (address == null) {
            return null;
        }
        return new AddressResponseDTO(address.getId(), address.getStreet(), address.getNumber(),
                address.getNeighborhood(), address.getCity(), address.getCep(), address.getComplement());
    }

    // remove caracteres não numéricos e normaliza para o formato E.164 brasileiro (+55 + DDD + número)
    private String normalizeTelephone(String telephone) {
        if (telephone == null || telephone.isBlank()) return null;

        String digits = telephone.replaceAll("\\D", "");

        // já informado com o código do país (55 + DDD + número)
        if (digits.startsWith("55") && digits.length() > 11) {
            return "+" + digits;
        }

        return "+55" + digits;
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) return null;

        return email.toLowerCase(Locale.ROOT);
    }

    private LocalDate today() {
        return customerTimeService.today();
    }
}

/*
* service responsável pelas configuraçoes do customer através do administrador
* */

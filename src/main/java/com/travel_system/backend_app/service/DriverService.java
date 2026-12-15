package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.constants.GlobalAppConstants;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.interfaces.mappers.DriverRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.DriverResponseMapper;
import com.travel_system.backend_app.model.Cnh;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.Driver;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverProfileDTO;
import com.travel_system.backend_app.model.dtos.request.*;
import com.travel_system.backend_app.model.dtos.response.CnhResponseDTO;
import com.travel_system.backend_app.model.dtos.response.DriverCnhExpirationDTO;
import com.travel_system.backend_app.model.dtos.response.DriverResponseDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserUUID;

@Service
public class DriverService {

    private final DriverRepository driverRepository;
    private final UserAccountRepository userAccountRepository;
    private final CustomerRepository customerRepository;
    private final TravelRepository travelRepository;

    private final UserAccountService userAccountService;
    private final CnhService cnhService;

    private final PasswordEncoder passwordEncoder;

    private final DriverResponseMapper driverResponseMapper;
    private final DriverRequestMapper driverRequestMapper;

    public DriverService(DriverRepository driverRepository, UserAccountRepository userAccountRepository, CustomerRepository customerRepository, TravelRepository travelRepository, CustomerTimeService customerTimeService, UserAccountService userAccountService, CnhService cnhService, PasswordEncoder passwordEncoder, DriverResponseMapper driverResponseMapper, DriverRequestMapper driverRequestMapper) {
        this.driverRepository = driverRepository;
        this.userAccountRepository = userAccountRepository;
        this.customerRepository = customerRepository;
        this.travelRepository = travelRepository;
        this.userAccountService = userAccountService;
        this.cnhService = cnhService;
        this.passwordEncoder = passwordEncoder;
        this.driverResponseMapper = driverResponseMapper;
        this.driverRequestMapper = driverRequestMapper;
    }

    @Transactional(readOnly = true)
    public Page<DriverResponseDTO> getAllDrivers(String email, String name, String lastName, String neighborhood, String areaOfActivity, Set<Shift> driverShifts, Pageable pageable) {
        UUID customerId = getCurrentTenant();
        if (customerId == null) {
            throw new IllegalStateException("Usuário sem Customer vinculado");
        }

        String normalizedEmail = email == null ? null : email.trim().toLowerCase(Locale.ROOT);

        // conjunto vazio ou nulo sem filtro de turno
        String[] shifts = (driverShifts == null || driverShifts.isEmpty())
                ? null
                : driverShifts.stream().map(Shift::name).toArray(String[]::new);

        Pageable pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        return driverRepository.findAllByOptionalParameters(
                customerId,
                        blankToNull(normalizedEmail),
                        blankToNull(name),
                        blankToNull(lastName),
                        blankToNull(neighborhood),
                        blankToNull(areaOfActivity),
                        shifts,
                        pageOnly)
                .map(driverResponseMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public Page<DriverResponseDTO> getDriversByStatus(GeneralStatus newDriverStatus, Pageable pageable) {
        if (newDriverStatus == null) newDriverStatus = GeneralStatus.ACTIVE;

        Page<Driver> driverByStatus = driverRepository.findAllByStatus(newDriverStatus, pageable);

        return driverByStatus.map(driverResponseMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public DriverResponseDTO getDriverById(UUID driverId) {
        return driverResponseMapper.toDTO(driverRepository.findById(driverId).orElseThrow(() -> new EntityNotFoundException("Driver não encontrado")));
    }

    @Transactional(readOnly = true)
    public DriverResponseDTO getDriverByCpf(CpfSearchRequestDTO dto) {
        String normalizeCpf = dto.cpf().replaceAll("\\D", "");

        return driverResponseMapper.toDTO(driverRepository.findByCpf(normalizeCpf).orElseThrow(() -> new EntityNotFoundException("Driver não encontrado")));
    }

    @Transactional(readOnly = true)
    public DriverResponseDTO getDriverByCnhNumber(CnhNumberSearchRequestDTO dto) {
        String normalizeCnhNumber = dto.cnhNumber().replaceAll("\\D", "");

        return driverResponseMapper.toDTO(driverRepository.findByCnhNumber(normalizeCnhNumber).orElseThrow(() -> new EntityNotFoundException("Driver não encontrado")));
    }

    // retorna motoristas cujo data de expiração estão proximas do parâmetro
    @Transactional(readOnly = true)
    public List<DriverCnhExpirationDTO> getDriversWithCnhExpiringSoon(Set<CnhCategory> cnhCategories, LocalDate thresholdDate) {
        return driverRepository.findDriversWithCnhExpiringUntil(cnhCategories, thresholdDate);
    }

    @Transactional(readOnly = true)
    public DriverResponseDTO getCurrentDriver() {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        Driver getDriverLoggedProfile = driverRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Motorista não encontrado para o email: " + authenticatedUserEmail));

        return driverResponseMapper.toDTO(getDriverLoggedProfile);
    }

    public Driver createForExistingAccount(UserAccount userAccount, UUID customerId, DriverProfileDTO dto) {

        if (driverRepository.existsByUserAccountIdIgnoringTenant(userAccount.getId())) {
            throw new DuplicateResourceException("Já existe esse driver cadastrado no sistema");
        }

        String normalizeTelephone = normalizeTelephone(dto.driverAccept().telephone());
        if (driverRepository.existsByTelephoneIgnoringTenant(normalizeTelephone)) {
            throw new DuplicateResourceException("O telefone informado já está em uso por outro usuário.");
        }

        String normalizeCpfField = normalizeField(dto.driverAccept().cpf());
        if (driverRepository.existsByCpfIgnoringTenant(normalizeCpfField)) {
            throw new DuplicateResourceException("O CPF informado já está em uso por outro usuário.");
        }

        String normalizeCnhNumberField = normalizeField(dto.driverAccept().cnhRequest().cnhNumber());

        if (driverRepository.existsByCnhNumberIgnoringTenant(normalizeCnhNumberField)) {
                throw new DuplicateResourceException("O número de CNH informado já está em uso por outro usuário.");
        }

        long countDriverInThisCustomer = countDriversInThisCustomer(customerId);

        if (countDriverInThisCustomer >= driverRegisterLimit(customerId)) {
            throw new EntityLimitExceededException("O limite de cadastro para Motoristas no seu plano foi atingido. Para mais cadastros faça um upgrade ou personalize seu plano.");
        }

        Driver driver = driverRequestMapper.toEntity(dto);

        // cria a CNH do motorista
        Cnh driverCnh = cnhService.createCnh(dto.driverAccept().cnhRequest(), customerId);

        driver.setCnh(driverCnh);

        driver.setTelephone(normalizeTelephone);
        driver.setCpf(normalizeCpfField);
        driver.setUserAccount(userAccount);
        driver.assignCustomer(customerId);
        driver.setStatus(GeneralStatus.ACTIVE);

        return driverRepository.save(driver);
    }

    @Transactional
    public DriverResponseDTO updateCurrentDriver(DriverUpdateDTO driverUpdateDTO) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        Driver driverLogged = driverRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Motorista não encontrado pelo email: " + authenticatedUserEmail));

        if (driverLogged.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountModificationException("Não é possível modificar dados de uma conta inativa");
        }

        UserAccount userAccount = driverLogged.getUserAccount();

        // validação p evitar duplicação de recursos no sistema
        if (driverUpdateDTO.email() != null && !driverUpdateDTO.email().isBlank()) {
            String normalizeEmail = driverUpdateDTO.email().toLowerCase(Locale.ROOT);

            if (!normalizeEmail.equals(userAccount.getEmail())) {
                if (userAccountRepository.existsByEmail(normalizeEmail)) {
                    throw new DuplicateResourceException("Email já em uso por outro usuário");
                }

                userAccount.setEmail(normalizeEmail);
            }
        }

        // telefone
        if (driverUpdateDTO.telephone() != null && !driverUpdateDTO.telephone().isBlank()) {
            String normalizeTelephone = normalizeTelephone(driverUpdateDTO.telephone());

            if (!normalizeTelephone.equals(driverLogged.getTelephone())) {
                if (driverRepository.existsByTelephoneIgnoringTenant(normalizeTelephone)) {
                    throw new DuplicateResourceException("O telefone informado já está em uso outro por outro usuário.");
                }

                driverLogged.setTelephone(normalizeTelephone);
            }
        }

        // cpf
        if (driverUpdateDTO.cpf() != null && !driverUpdateDTO.cpf().isBlank()) {
            String normalizeCpfField = normalizeField(driverUpdateDTO.cpf());

            if (!normalizeCpfField.equals(driverLogged.getCpf())) {
                if (driverRepository.existsByCpfIgnoringTenant(normalizeCpfField)) {
                    throw new DuplicateResourceException("CPF já em uso por outro usuário");
                }

                driverLogged.setCpf(normalizeCpfField);
            }
        }

        // update da cnh
        if (driverUpdateDTO.cnhUpdate() != null) {
            updateDriverCnh(driverLogged, driverUpdateDTO.cnhUpdate());
        }

        driverRequestMapper.driverUpdateFromDTO(driverUpdateDTO, driverLogged);

        if (driverUpdateDTO.password() != null && !driverUpdateDTO.password().isBlank()) {
            userAccountService.changePassword(userAccount, passwordEncoder.encode(driverUpdateDTO.password()));
        }

        Driver savedDriver = driverRepository.save(driverLogged);

        return driverResponseMapper.toDTO(savedDriver);
    }

    @Transactional
    public void updateDriver(UpdateStatusDTO driverStatus) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        Driver driver = driverRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Motorista não encontrado para o email: " + authenticatedUserEmail));

        if (driver.getStatus() == driverStatus.status()) {
            throw new DuplicateResourceException("Motorista já com o status " + driverStatus.status());
        }

        boolean hasActiveTravel = travelRepository.existsByDriverIdAndTravelStatusIn(driver.getId(), List.of(TravelStatus.PENDING, TravelStatus.TRAVELLING));

        if (hasActiveTravel) {
            throw new BusinessRuleException(BusinessErrorCode.DRIVER_HAS_TRIP_IN_PROGRESS, Map.of());
        }

        // verifica se o motorista possui uma viagem agendada
        if (travelRepository.existsByDriverIdAndScheduledTrip(driver.getId())) {
            throw new BusinessRuleException(
                    BusinessErrorCode.DRIVER_HAS_SCHEDULED_TRAVEL,
                    Map.of());
        }

        driver.setStatus(driverStatus.status());

        driverRepository.save(driver);
    }

    protected long countDriversInThisCustomer(UUID customerId) {
        return driverRepository.countDriverInThisCustomer(customerId);
    }

    private void updateDriverCnh(Driver driver, CnhUpdateDTO dto) {
        if (driver.getCnh() == null) {
            throw new CnhNotFoundException("Não foi possível atualizar a CNH: os dados da CNH não foram encontrados. Verifique você tem uma CNH cadastrada.");
        }

        Cnh driverCnh = driver.getCnh();

        // cnh number
        if (dto.cnhNumber() != null && !dto.cnhNumber().isBlank()) {
            String normalizeCnhNumberField = normalizeField(dto.cnhNumber());

            if (!normalizeCnhNumberField.equals(driver.getCnh().getCnhNumber())) {
                if (driverRepository.existsByCnhNumberIgnoringTenant(normalizeCnhNumberField)) {
                    throw new DuplicateResourceException("Esse número de CNH já em uso por outro usuário");
                }

                driverCnh.setCnhNumber(normalizeCnhNumberField);
            }
        }

        // cnh categories
        if (dto.cnhCategories() != null && !dto.cnhCategories().isEmpty()) {
            driverCnh.getCnhCategories().addAll(EnumSet.copyOf(dto.cnhCategories()));
        }

        // cnhExpirationDate
        if (dto.cnhExpirationDate() != null) {
            driverCnh.setCnhExpirationDate(dto.cnhExpirationDate());
        }

        // cnhFirstIssueDate
        if (dto.cnhFirstIssueDate() != null) {
            driverCnh.setCnhFirstIssueDate(dto.cnhFirstIssueDate());
        }

    }

    private long driverRegisterLimit(UUID customerId) {
        Customer customer = customerRepository.findById(customerId).orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        return customer.getPlan().getMaxDrivers();
    }

    // "123.456.789-00" e "12345678900" viram o mesmo valor
    private String normalizeField(String field) {
        return field == null ? null : field.replaceAll("\\D", "");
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

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}

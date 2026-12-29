package com.travel_system.backend_app.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.interfaces.mappers.CustomerRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.request.*;
import com.travel_system.backend_app.model.dtos.response.CustomerOperationDataResponseDTO;
import com.travel_system.backend_app.model.dtos.security.SensitiveOperationAuthorizationResult;
import com.travel_system.backend_app.model.dtos.security.SensitiveOperationResponseDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.CityRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.PlatformAdministratorRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.travel_system.backend_app.model.enums.BusinessErrorCode.DUPLICATE_CUSTOMER_PLAN;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CityRepository cityRepository;
    private final UserAccountRepository userAccountRepository;
    private final PlatformAdministratorRepository platformAdministratorRepository;

    private final RefreshTokenService refreshTokenService;
    private final SetupAuthenticationService setupAuthenticationService;
    private final SensitiveOperationService sensitiveOperationService;

    private final CustomerResponseMapper customerResponseMapper;
    private final CustomerRequestMapper customerRequestMapper;

    public CustomerService(CustomerRepository customerRepository, CityRepository cityRepository, UserAccountRepository userAccountRepository, PlatformAdministratorRepository platformAdministratorRepository, RefreshTokenService refreshTokenService, SetupAuthenticationService setupAuthenticationService, SensitiveOperationService sensitiveOperationService, CustomerResponseMapper customerResponseMapper, CustomerRequestMapper customerRequestMapper) {
        this.customerRepository = customerRepository;
        this.cityRepository = cityRepository;
        this.userAccountRepository = userAccountRepository;
        this.platformAdministratorRepository = platformAdministratorRepository;
        this.refreshTokenService = refreshTokenService;
        this.setupAuthenticationService = setupAuthenticationService;
        this.sensitiveOperationService = sensitiveOperationService;
        this.customerResponseMapper = customerResponseMapper;
        this.customerRequestMapper = customerRequestMapper;
    }

    @Transactional(readOnly = true)
    public Page<CustomerOperationDataResponseDTO> getAllCustomers(String name, String cnpj, String contactEmail, String contactTelephone, GeneralStatus status, ClientSector clientSector, CustomerPlan plan, Pageable pageable) {

        String normalizeEmail = contactEmail == null ? null : contactEmail.toLowerCase(Locale.ROOT);

        return customerRepository.findAllByOptionalFilters(
                blankToNull(name),
                        blankToNull(normalizeField(cnpj)),
                        blankToNull(normalizeEmail),
                        blankToNull(normalizeTelephone(contactTelephone)),
                        status == null ? GeneralStatus.ACTIVE : status,
                        clientSector,
                        plan,
                        pageable)
                .map(customerResponseMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public CustomerOperationDataResponseDTO findById(UUID id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        return customerResponseMapper.toDTO(customer);
    }

    @Transactional(readOnly = true)
    public CustomerOperationDataResponseDTO findBySlug(String slug) {
        Customer customer = customerRepository.findBySlug(slug)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        return customerResponseMapper.toDTO(customer);
    }

    @Transactional
    public CustomerOperationDataResponseDTO createCustomer(CustomerOperationDataRequestDTO dto) {
        /* a city precisa ser cadastrada antes
         * o customer sempre começa com o plano LITE, caso seja um plano maior alterar em endpoint próprio
         * esse create será para criar o customer com dados operacionais básicos usados pela equipe Ziggo. Dados operacionais do próprio Customer
         * são cadastrados em endpoint específico pelo próprio Administrador do customer.
        */

        City city = cityRepository.findById(dto.cityId())
                .orElseThrow(() -> new CityNotFoundException("City não encontrada"));

        if (city.getStatus() == GeneralStatus.INACTIVE) {
            throw new DomainValidationException("A cidade informada não está ativa no sistema");
        }

        // valida existência de dados duplicados a nível global
        String normalizeCnpjField = normalizeField(dto.cnpj());
        if (customerRepository.existsByCnpjIgnoringTenant(normalizeCnpjField)) {
            throw new DuplicateResourceException("Customer com esse CNPJ já existe no sistema");
        }

        String normalizeSlugField = normalizeSlugField(dto.slug());
        if (customerRepository.existsBySlugIgnoringTenant(normalizeSlugField)) {
            throw new DuplicateResourceException("Customer com esse slug já existe no sistema");
        }

        if (customerRepository.existsByLegalNameIgnoringTenant(dto.legalName())) {
            throw new DuplicateResourceException("Customer com esse nome legal já existe no sistema");
        }

        String normalizeEmail = dto.contactEmail() == null ? null : dto.contactEmail().toLowerCase(Locale.ROOT);
        if (customerRepository.existsByContactEmailIgnoringTenant(normalizeEmail)) {
            throw new DuplicateResourceException("Customer com esse email de contato já existe no sistema");
        }

        String normalizeTelephone = normalizeTelephone(dto.contactTelephone());
        if (customerRepository.existsByContactTelephoneIgnoringTenant(normalizeTelephone)) {
            throw new DuplicateResourceException("Customer com esse telefone de contato já existe no sistema");
        }

        Customer customer = customerRequestMapper.toEntity(dto);

        customer.setCity(city);

        customer.setCnpj(normalizeCnpjField);
        customer.setContactEmail(normalizeEmail);
        customer.setContactTelephone(normalizeTelephone);
        customer.setSlug(normalizeSlugField);

        city.addCustomer(customer);

        Customer savedCustomer = customerRepository.save(customer);

        return customerResponseMapper.toDTO(savedCustomer);
    }

    @Transactional
    public CustomerOperationDataResponseDTO updateCustomer(UUID id, CustomerUpdateDTO customerUpdateDTO) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.INACTIVE) {
            throw new CustomerInactiveException("Não é possível realizar essa operação pois o customer está inativo no sistema");
        }

        // valida e realiza update do email e do telefone manualmente
        validateDuplicatedDataOnUpdate(customerUpdateDTO, customer);

        customerRequestMapper.updateEntityFromDTO(customerUpdateDTO, customer);

        return customerResponseMapper.toDTO(customerRepository.save(customer));
    }

    // mudar plano (adc mais limitações aos planos)

    @Transactional
    public SensitiveOperationResponseDTO updateCustomerPlan(ChangeCustomerPlanPayload dto) {
        String normalizeCnpjField = normalizeField(dto.cnpj());

        Customer customer = customerRepository.findByCnpj(normalizeCnpjField)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.INACTIVE) {
            throw new CustomerInactiveException("Não é possível modificar o plano de um customer inativo no sistema");
        }

        if (customer.getPlan().equals(dto.newPlan())) {
            throw new BusinessRuleException(DUPLICATE_CUSTOMER_PLAN, Map.of());
        }

        // operação sensível
        String email = getAuthenticatedUserEmail().toLowerCase(Locale.ROOT).trim();

        // chama autenticação novamente
        setupAuthenticationService.consumeSensitiveOperationPermission(email, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);

        SensitiveOperationAuthorizationResult sensitiveOperationAuthorization = sensitiveOperationService.createSensitiveOperationAuthorization(email, dto);

        SensitiveOperation sensitiveOperation = sensitiveOperationAuthorization.sensitiveOperation();

        return new SensitiveOperationResponseDTO(
                sensitiveOperation.getId(),
                sensitiveOperation.getSensitiveOperationStatus(),
                "Verifique o e-mail de aprovação para concluir a operação",
                sensitiveOperation.getExpiresAt()
        );
    }

    @Transactional
    public SensitiveOperationResponseDTO requestCustomerActivation(CustomerChangeStatusDTO dto) {

        if (dto.status() == GeneralStatus.INACTIVE) {
            throw new DomainValidationException("Não é possível prosseguir, o status informado é inválido.");
        }

        // busca com lock
        Customer customer = customerRepository.findByCnpj(normalizeField(dto.cnpj()))
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.ACTIVE) {
            throw new DomainValidationException("Não é possível prosseguir, o customer já está ativo");
        }

        // o customer precisa obrigatoriamente de uma city vinculada para ser ativo no sistema
        if (customer.getCity() == null) {
            throw new DomainValidationException("O Customer precisa obrigatoriamente de uma city vinculada");
        }

        String authenticatedUserEmail = getAuthenticatedUserEmail();

        // chama autenticação novamente
        setupAuthenticationService.consumeSensitiveOperationPermission(authenticatedUserEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);

        // operação sensível
        SensitiveOperationAuthorizationResult sensitiveOperationAuthorization = sensitiveOperationService.createSensitiveOperationAuthorization(authenticatedUserEmail, dto);

        SensitiveOperation sensitiveOperation = sensitiveOperationAuthorization.sensitiveOperation();

        return new SensitiveOperationResponseDTO(
                sensitiveOperation.getId(),
                sensitiveOperation.getSensitiveOperationStatus(),
                "Verifique o e-mail de aprovação para concluir a operação",
                sensitiveOperation.getExpiresAt()
        );

    }

    @Transactional
    public SensitiveOperationResponseDTO requestCustomerDeactivation(CustomerChangeStatusDTO dto) {

        if (dto.status() == GeneralStatus.ACTIVE) {
            throw new DomainValidationException("Não é possível prosseguir, o status informado é inválido.");
        }

        Customer customer = customerRepository.findByCnpj(normalizeField(dto.cnpj()))
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.INACTIVE) {
            throw new CustomerInactiveException("Não é possível prosseguir, o customer informado já está inativo.");
        }

        String authenticatedUserEmail = getAuthenticatedUserEmail();

        // chama autenticação novamente
        setupAuthenticationService.consumeSensitiveOperationPermission(authenticatedUserEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);

        // operação sensível
        SensitiveOperationAuthorizationResult sensitiveOperationAuthorization = sensitiveOperationService.createSensitiveOperationAuthorization(authenticatedUserEmail, dto);

        SensitiveOperation sensitiveOperation = sensitiveOperationAuthorization.sensitiveOperation();

        return new SensitiveOperationResponseDTO(
                sensitiveOperation.getId(),
                sensitiveOperation.getSensitiveOperationStatus(),
                "Verifique o e-mail de aprovação para concluir a operação",
                sensitiveOperation.getExpiresAt()
        );
    }


    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    // valida duplicidade a nível global apenas dos campos enviados e que realmente mudaram
    private void validateDuplicatedDataOnUpdate(CustomerUpdateDTO dto, Customer customer) {
        String normalizeSlugField = normalizeSlugField(dto.slug());
        if (normalizeSlugField != null && !normalizeSlugField.equals(customer.getSlug())) {
            if (customerRepository.existsBySlugIgnoringTenant(normalizeSlugField)) {
                throw new DuplicateResourceException("Customer com esse slug já existe no sistema");
            }

            customer.setSlug(normalizeSlugField);
        }

        if (dto.legalName() != null && !dto.legalName().equals(customer.getLegalName())
                && customerRepository.existsByLegalNameIgnoringTenant(dto.legalName())) {
            throw new DuplicateResourceException("Customer com esse nome legal já existe no sistema");
        }

        String normalizeEmail = dto.contactEmail() == null ? null : dto.contactEmail().toLowerCase(Locale.ROOT);
        if (normalizeEmail != null && !normalizeEmail.equals(customer.getContactEmail())) {
            if (customerRepository.existsByContactEmailIgnoringTenant(normalizeEmail)) {
                throw new DuplicateResourceException("Customer com esse email de contato já existe no sistema");
            }

            customer.setContactEmail(normalizeEmail);
        }

        String normalizeTelephone = normalizeTelephone(dto.contactTelephone());
        if (normalizeTelephone != null && !normalizeTelephone.equals(customer.getContactTelephone())) {
            if (customerRepository.existsByContactTelephoneIgnoringTenant(normalizeTelephone)) {
                throw new DuplicateResourceException("Customer com esse telefone de contato já existe no sistema");
            }

            customer.setContactTelephone(normalizeTelephone);
        }
    }

    // "123.456.789-00" e "12345678900" viram o mesmo valor
    private String normalizeField(String field) {
        return field == null ? null : field.replaceAll("\\D", "");
    }

    private String normalizeSlugField(String slug) {
        if (slug == null || slug.isBlank()) return null;

        return slug.trim().toLowerCase(Locale.ROOT);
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
}

/*
* service operacional dos customers
* apenas para administradores do ziggo
* */
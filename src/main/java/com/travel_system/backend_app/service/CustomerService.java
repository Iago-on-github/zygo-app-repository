package com.travel_system.backend_app.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.interfaces.mappers.CustomerRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerResponseMapper;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.ChangeCustomerPlanPayload;
import com.travel_system.backend_app.model.dtos.request.CustomerOperationDataRequestDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.UpdateStatusDTO;
import com.travel_system.backend_app.model.dtos.response.CustomerOperationDataResponseDTO;
import com.travel_system.backend_app.model.dtos.security.SensitiveOperationAuthorizationResult;
import com.travel_system.backend_app.model.dtos.security.SensitiveOperationResponseDTO;
import com.travel_system.backend_app.model.enums.ClientSector;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.repository.CityRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CityRepository cityRepository;
    private final UserAccountRepository userAccountRepository;

    private final SetupAuthenticationService setupAuthenticationService;
    private final SensitiveOperationService sensitiveOperationService;

    private final CustomerResponseMapper customerResponseMapper;
    private final CustomerRequestMapper customerRequestMapper;

    public CustomerService(CustomerRepository customerRepository, CityRepository cityRepository, UserAccountRepository userAccountRepository, SetupAuthenticationService setupAuthenticationService, SensitiveOperationService sensitiveOperationService, CustomerResponseMapper customerResponseMapper, CustomerRequestMapper customerRequestMapper) {
        this.customerRepository = customerRepository;
        this.cityRepository = cityRepository;
        this.userAccountRepository = userAccountRepository;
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
                        blankToNull(cnpj),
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

        // valida existência de dados duplicados a nível global
        String normalizeCnpjField = normalizeField(dto.cnpj());
        if (customerRepository.existsByCnpjIgnoringTenant(normalizeCnpjField)) {
            throw new DuplicateResourceException("Customer com esse CNPJ já existe no sistema");
        }

        if (customerRepository.existsBySlugIgnoringTenant(dto.slug())) {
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
        if (!customerRepository.existsByCnpj(dto.cnpj())) {
            throw new CustomerNotFoundException("Customer não encontrado");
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
    public void updateCustomerStatus(UUID id, UpdateStatusDTO dto) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == dto.status()) throw new DuplicateResourceException("Customer já possui o status: " + dto.status());

        // o customer precisa obrigatoriamente de uma city vinculada para ser ativo no sistema
        if (customer.getCity() == null) {
            throw new DomainValidationException("O Customer precisa obrigatoriamente de uma city vinculada");
        }

        customer.setStatus(dto.status());

        customerRepository.save(customer);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    // valida duplicidade a nível global apenas dos campos enviados e que realmente mudaram
    private void validateDuplicatedDataOnUpdate(CustomerUpdateDTO dto, Customer customer) {
        if (dto.slug() != null && !dto.slug().equals(customer.getSlug())
                && customerRepository.existsBySlugIgnoringTenant(dto.slug())) {
            throw new DuplicateResourceException("Customer com esse slug já existe no sistema");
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


        String normalizeTelephone = normalizeTelephone(customer.getContactTelephone());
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
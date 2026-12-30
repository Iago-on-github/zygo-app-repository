package com.travel_system.backend_app.service.strategies.customer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.events.CloseOpenRabbitMQConnectionsEvent;
import com.travel_system.backend_app.events.CustomerDeactivatedEvent;
import com.travel_system.backend_app.exceptions.CustomerInactiveException;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.PayloadNotFoundException;
import com.travel_system.backend_app.interfaces.SensitiveOperationExecutorStrategy;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.Invitation;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.CustomerChangeStatusDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.repository.*;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.RefreshTokenService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Component
public class CustomerDeactivateExecutor implements SensitiveOperationExecutorStrategy {

    private final CustomerRepository customerRepository;
    private final UserAccountRepository userAccountRepository;
    private final InvitationRepository invitationRepository;
    private final DriverRepository driverRepository;
    private final StudentRepository studentRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    private final CustomerTimeService customerTimeService;
    private final ObjectMapper objectMapper;

    private final ApplicationEventPublisher eventPublisher;

    /*
    * tempo até os usuários do customer serem desvinculados via job
    * */
    @Value("${customer.deactivation-grace-period}")
    private Duration deactivationGracePeriod;

    public CustomerDeactivateExecutor(CustomerRepository customerRepository, UserAccountRepository userAccountRepository, InvitationRepository invitationRepository, DriverRepository driverRepository, StudentRepository studentRepository, RefreshTokenRepository refreshTokenRepository, CustomerTimeService customerTimeService, ObjectMapper objectMapper, ApplicationEventPublisher eventPublisher) {
        this.customerRepository = customerRepository;
        this.userAccountRepository = userAccountRepository;
        this.invitationRepository = invitationRepository;
        this.driverRepository = driverRepository;
        this.studentRepository = studentRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.customerTimeService = customerTimeService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public SensitiveOperationType supports() {
        return SensitiveOperationType.CUSTOMER_DEACTIVATED;
    }

    @Override
    public void execute(SensitiveOperation operation) throws JsonProcessingException {
        if (operation.getPayload() == null) {
            throw new PayloadNotFoundException("Payload de desativação do customer não encontrado para a operação sensível: " + operation.getId());
        }

        String payload = operation.getPayload();
        CustomerChangeStatusDTO customerChangeStatusDTO;

        try {
            customerChangeStatusDTO = objectMapper.readValue(payload, CustomerChangeStatusDTO.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Ocorreu um erro durante a desativação do Customer", e);
        }

        // busca com lock
        Customer customer = customerRepository.findByCnpj(normalizeField(customerChangeStatusDTO.cnpj()))
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.INACTIVE) {
            throw new CustomerInactiveException("Não é possível prosseguir, o customer informado já está inativo.");
        }

        Instant now = instant();

        customer.setStatus(GeneralStatus.INACTIVE);
        customer.setDeactivatedAt(now);
        customer.setUsersUnlinkedAt(null); // os usuáros não são desvinculados de forma instantânea

        // busca os users IDs
        List<UUID> userAccountIds = userAccountRepository.findAllUserProfileByCustomerId(customer.getId());

        // revoga as sessions atuais
        refreshTokenRepository.revokeAllActiveByUsers(userAccountIds, TokenRevokedReason.CUSTOMER_DEACTIVATE, now);

        // revoga os convites pendentes
        invitationRepository.revokeAllPendingInvitationsByCustomer(customer.getId(), now);

        Instant usersUnlinkAt = customer.getDeactivatedAt().plus(deactivationGracePeriod);

        // publica evento para lançamento de emails informativos para os usuários
        eventPublisher.publishEvent(new CustomerDeactivatedEvent(customer.getId(), userAccountIds, usersUnlinkAt));

        List<UUID> driverIds = driverRepository.findAllByCustomerId(customer.getId());
        List<UUID> studentIds = studentRepository.findAllByCustomerId(customer.getId());

        // publica evento para fechar as conexões de estudantes e motoristas no rabbitmq
        eventPublisher.publishEvent(new CloseOpenRabbitMQConnectionsEvent(customer.getId(), driverIds, studentIds));
    }

    private Instant instant() {
        return customerTimeService.instant();
    }

    private String normalizeField(String field) {
        return field == null ? null : field.replaceAll("\\D", "");
    }

}

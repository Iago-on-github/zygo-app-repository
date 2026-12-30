package com.travel_system.backend_app.service.strategies.customer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.events.CustomerActivateEvent;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.exceptions.PayloadNotFoundException;
import com.travel_system.backend_app.interfaces.SensitiveOperationExecutorStrategy;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.CustomerChangeStatusDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
public class CustomerActivateExecutor implements SensitiveOperationExecutorStrategy {

    private final CustomerRepository customerRepository;
    private final UserAccountRepository userAccountRepository;

    private final CustomerTimeService customerTimeService;
    private final ObjectMapper objectMapper;

    private final ApplicationEventPublisher eventPublisher;

    public CustomerActivateExecutor(CustomerRepository customerRepository, UserAccountRepository userAccountRepository, CustomerTimeService customerTimeService, ObjectMapper objectMapper, ApplicationEventPublisher eventPublisher) {
        this.customerRepository = customerRepository;
        this.userAccountRepository = userAccountRepository;
        this.customerTimeService = customerTimeService;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public SensitiveOperationType supports() {
        return SensitiveOperationType.CUSTOMER_ACTIVATE;
    }

    @Override
    public void execute(SensitiveOperation operation) {
        if (operation.getPayload() == null) {
            throw new PayloadNotFoundException("Payload de re-ativação do customer não encontrado para a operação sensível: " + operation.getId());
        }

        String payload = operation.getPayload();
        CustomerChangeStatusDTO customerChangeStatusDTO;

        try {
            customerChangeStatusDTO = objectMapper.readValue(payload, CustomerChangeStatusDTO.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Ocorreu um erro durante a re-ativação do Customer: ", e);
        }

        // realiza a busca do customer novamente com lock
        Customer customer = customerRepository.findByCnpj(normalizeField(customerChangeStatusDTO.cnpj()))
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.ACTIVE) {
            throw new DomainValidationException("Não é possível prosseguir, o customer já está ativo");
        }

        if (customer.getCity() == null) {
            throw new DomainValidationException("O Customer precisa obrigatoriamente de uma city vinculada");
        }


        // depois dos 7d, onde já não há mais nenhum usuário vínculado apenas reativa e manda email para o contato principal do customer
        if (customer.getUsersUnlinkedAt() != null) {
            customer.setStatus(GeneralStatus.ACTIVE);

            eventPublisher.publishEvent(new CustomerActivateEvent(customer.getId(), List.of(), customer.getContactEmail(), true, instant()));

        }

        // antes do período de 7d reativa mandando email para os usuários e para o customer
        if (customer.getUsersUnlinkedAt() == null) {
            customer.setStatus(GeneralStatus.ACTIVE);
            customer.setDeactivatedAt(null);

            List<UUID> userAccountIds = userAccountRepository.findAllUserProfileByCustomerId(customer.getId());

            eventPublisher.publishEvent(new CustomerActivateEvent(customer.getId(), userAccountIds, customer.getContactEmail(), false, instant()));
        }

    }

    private String normalizeField(String field) {
        return field == null ? null : field.replaceAll("\\D", "");
    }

    private Instant instant() {
        return customerTimeService.instant();
    }
}

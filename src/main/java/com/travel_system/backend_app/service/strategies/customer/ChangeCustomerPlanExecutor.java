package com.travel_system.backend_app.service.strategies.customer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.interfaces.SensitiveOperationExecutorStrategy;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.ChangeCustomerPlanPayload;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.repository.CustomerRepository;
import org.springframework.stereotype.Component;

import java.util.Map;

import static com.travel_system.backend_app.model.enums.BusinessErrorCode.DUPLICATE_CUSTOMER_PLAN;

@Component
public class ChangeCustomerPlanExecutor implements SensitiveOperationExecutorStrategy {

    private final CustomerRepository customerRepository;

    private final ObjectMapper objectMapper;

    public ChangeCustomerPlanExecutor(CustomerRepository customerRepository, ObjectMapper objectMapper) {
        this.customerRepository = customerRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    public SensitiveOperationType supports() {
        return SensitiveOperationType.CHANGE_CUSTOMER_PLAN;
    }

    @Override
    public void execute(SensitiveOperation operation) throws JsonProcessingException {
        if (operation.getPayload() == null) {
            throw new PayloadNotFoundException("Payload de atualização do plano não encontrado para a operação sensível: " + operation.getId());
        }

        String payload = operation.getPayload();
        ChangeCustomerPlanPayload changeCustomerPlanPayload;
        try {
            changeCustomerPlanPayload = objectMapper.readValue(payload, ChangeCustomerPlanPayload.class);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Ocorreu um erro durante a mudança de plano para o Customer", e);
        }

        Customer customer = customerRepository.findByCnpj(normalizeField(changeCustomerPlanPayload.cnpj()))
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        if (customer.getStatus() == GeneralStatus.INACTIVE) {
            throw new CustomerInactiveException("Não é possível modificar o plano de um customer inativo no sistema");
        }

        customer.getPlan().validateChangeTo(changeCustomerPlanPayload.newPlan());

        CustomerPlan newCustomerPlan = changeCustomerPlanPayload.newPlan();

        customer.setPlan(newCustomerPlan);

        // manda email de notificação para o customer

        customerRepository.save(customer);
    }

    private String normalizeField(String field) {
        return field == null ? null : field.replaceAll("\\D", "");
    }

}

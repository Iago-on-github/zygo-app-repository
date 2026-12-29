package com.travel_system.backend_app.guards;

import com.travel_system.backend_app.exceptions.BusinessRuleException;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.service.S3StorageService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.travel_system.backend_app.model.enums.BusinessErrorCode.CUSTOMER_DEACTIVATED;

/*
* responsável por gerenciar um bloqueio de acesso para usuários de um customer inativo
*
* o customer é inativado e os usuários são removidos via job depois de 7d. Durante esse período, essa guard garante que
* não haja possibilidade de login para esses usuários
* */

@Component
public class CustomerAccessGuard {

    private final CustomerRepository customerRepository;

    private final S3StorageService s3StorageService;

    public CustomerAccessGuard(CustomerRepository customerRepository, S3StorageService s3StorageService) {
        this.customerRepository = customerRepository;
        this.s3StorageService = s3StorageService;
    }

    public void assertActive(UUID customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        GeneralStatus status = customer.getStatus();

        if (status == GeneralStatus.INACTIVE) {
            Map<String, Object> passDetailsThroughException = buildExceptionDetailsMap(customer);

            throw new BusinessRuleException(CUSTOMER_DEACTIVATED, passDetailsThroughException);
        }
    }

    private Map<String, Object> buildExceptionDetailsMap(Customer customer) {
        String name = customer.getName();
        String cnpj = customer.getCnpj();
        String logoUrl = customer.getLogoUrl();
        String contactEmail = customer.getContactEmail();
        String contactTelephone = customer.getContactTelephone();

        Map<String, Object> map = new HashMap<>();
        map.put("customerName", name);
        map.put("customerCnpj", cnpj);
        map.put("customerLogo", s3StorageService.getPublicUrl(logoUrl));
        map.put("customerContactEmail", contactEmail);
        map.put("customerContactTelephone", contactTelephone);

        return map;
    }
}

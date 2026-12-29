package com.travel_system.backend_app.listeners.send_emails;

import com.travel_system.backend_app.events.CustomerDeactivatedEvent;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.EmailService;
import com.travel_system.backend_app.service.S3StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class CustomerDeactivatedListener {
    private final Logger log = LoggerFactory.getLogger(CustomerDeactivatedListener.class);

    private final UserAccountRepository userAccountRepository;
    private final CustomerRepository customerRepository;

    private final S3StorageService s3StorageService;
    private final EmailService emailService;

    public CustomerDeactivatedListener(UserAccountRepository userAccountRepository, CustomerRepository customerRepository, S3StorageService s3StorageService, EmailService emailService) {
        this.userAccountRepository = userAccountRepository;
        this.customerRepository = customerRepository;
        this.s3StorageService = s3StorageService;
        this.emailService = emailService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("sendCustomerChangeStatusEmailTaskExecutor")
    public void sendDeactivateCustomerEmailInfo(CustomerDeactivatedEvent event) {
        List<UUID> userAccountIds = event.userIds();

        Customer customer = customerRepository.findById(event.customerId()).orElse(null);

        if (customer == null) {
            log.warn("[sendDeactivateCustomerEmailInfo] - customer {} não encontrado ", event.customerId());
            return;
        }

        Map<String, Object> customerInfoDetails = buildCustomerInfoDetails(customer);

        userAccountRepository.findAllById(userAccountIds).forEach(userAccount -> {
            if (userAccount.getUserAccountType() == UserAccountType.UNASSIGNED) {
                return;
            }

            sendSafely(
                    event.customerId(),
                    userAccount.getId(),
                    () -> emailService.sendCustomerDeactivateEmailToUser(userAccount.getEmail(), customerInfoDetails, event.unlinkAt())
            );
        });
    }

    private Map<String, Object> buildCustomerInfoDetails(Customer customer) {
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

    private void sendSafely(UUID customerId, UUID userAccountId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[sendDeactivateCustomerEmailInfo] - ocorreu um erro durante o envio do email para um user {} do customer {}. Cause: {} ", userAccountId, customerId, e.getMessage());
        }
    }
}

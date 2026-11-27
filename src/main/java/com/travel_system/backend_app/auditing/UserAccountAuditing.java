package com.travel_system.backend_app.auditing;

import com.travel_system.backend_app.model.AccountRemovalAudit;
import com.travel_system.backend_app.model.enums.AuditAction;
import com.travel_system.backend_app.model.enums.AuditReason;
import com.travel_system.backend_app.repository.AccountRemovalAuditRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/*
* auditoria sobre a conta (userAccount)
*
* */

@Component
public class UserAccountAuditing {

    private final AccountRemovalAuditRepository accountRemovalAuditRepository;

    public UserAccountAuditing(AccountRemovalAuditRepository accountRemovalAuditRepository) {
        this.accountRemovalAuditRepository = accountRemovalAuditRepository;
    }

    // auditoria de remoção de conta automática pelo sistema
    public void registerAccountRemovalAudit(UUID userAccountId, AuditAction action, AuditReason reason, Instant executedAt) {
        AccountRemovalAudit accountRemovalAudit = new AccountRemovalAudit();

        accountRemovalAudit.setUserAccountId(userAccountId);
        accountRemovalAudit.setAction(action);
        accountRemovalAudit.setReason(reason);
        accountRemovalAudit.setExecutedAt(executedAt);

        accountRemovalAuditRepository.save(accountRemovalAudit);
    }
}

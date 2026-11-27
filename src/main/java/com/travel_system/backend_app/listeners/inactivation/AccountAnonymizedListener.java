package com.travel_system.backend_app.listeners.inactivation;

import com.travel_system.backend_app.events.inactivation.AccountAnonymizedEvent;
import com.travel_system.backend_app.model.enums.AuditAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AccountAnonymizedListener {
    private final Logger log = LoggerFactory.getLogger(AccountAnonymizedListener.class);
    /*
     * aq fica somente para o log e as métricas, roda sem async e na mesma transação do método que o chama
     *
     * registra id, ação efetuada e a data
     * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void registerAccountAnonymizedAudit(AccountAnonymizedEvent event) {
        AuditAction action = AuditAction.DELETED;

        log.info(
                "[registerAccountRemovalAudit] - Auditoria de conta removida: " +
                        "Id: {}, Action: {}, Date: {}",
                event.userAccountId(),
                action,
                event.anonymizedAt()
        );
    }
}

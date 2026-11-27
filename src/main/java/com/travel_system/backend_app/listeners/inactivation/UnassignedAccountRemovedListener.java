package com.travel_system.backend_app.listeners.inactivation;

import com.travel_system.backend_app.events.inactivation.UnassignedAccountRemovedEvent;
import com.travel_system.backend_app.model.enums.AuditAction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class UnassignedAccountRemovedListener {
    private final Logger log = LoggerFactory.getLogger(UnassignedAccountRemovedListener.class);

    /*
    * registra que o evento de remoção de conta aconteceupara servir principalmente a 3 motivos:
    * lgpd: demonstrar quais dados foram removidos, quando e o motivo.
    * suporte: poder ter uma visão clara e objetiva do pq a conta foi removida
    * métricas: de quantias contas o processo remove
    * */

    /*
    * aq fica somente para o log e as métricas, roda sem async e na mesma transação do método que o chama
    *
    * registra id, ação efetuada e a data
    * */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void registerAccountRemovalAudit(UnassignedAccountRemovedEvent event) {
        AuditAction action = AuditAction.DELETED;

        log.info(
                "[registerAccountRemovalAudit] - Auditoria de conta removida: " +
                        "Id: {}, Action: {}, Date: {}",
                event.userAccountId(),
                action,
                event.removedAt()
        );
    }
}

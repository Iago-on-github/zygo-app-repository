package com.travel_system.backend_app.listeners;

import com.travel_system.backend_app.events.MinorResponsibleWarningEvent;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.service.CustomerRequirementsNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.UUID;

@Component
public class MinorResponsibleWarningListener {
    private final Logger log = LoggerFactory.getLogger(MinorResponsibleWarningListener.class);

    private final StudentRepository studentRepository;

    private final CustomerRequirementsNotificationService customerRequirementsNotificationService;

    public MinorResponsibleWarningListener(StudentRepository studentRepository, CustomerRequirementsNotificationService customerRequirementsNotificationService) {
        this.studentRepository = studentRepository;
        this.customerRequirementsNotificationService = customerRequirementsNotificationService;
    }

    /*
    * envia lembretes para estudantes avisando sobre o requerimento de vínculo com responsável
    *
    * age somente avisando previamente, no bloqueio em si, não enviada nada
    * */

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Async("documentNotificationTaskExecutor")
    public void sendWarningsToMinorStudentsForResponsibleRequirement(MinorResponsibleWarningEvent event) {
        // verifica se o estudante não ganhou um responsável antes do envio
        Student student = studentRepository.findById(event.studentId())
                .orElse(null);

        if (student == null) {
            return;
        }

        // ganhou responsável
        if (student.getResponsibleAdult() != null) {
            return;
        }

        sendSafely("sendMinorWarningAboutResponsibleRequirement", event.studentId(), () -> customerRequirementsNotificationService.sendMinorWarningAboutResponsibleRequirement(event));

    }

    private void sendSafely(String contextName, UUID studentId, Runnable send) {
        try {
            send.run();
        } catch (Exception e) {
            log.warn("[{}] falha durante o envio para o estudante: {}", contextName, studentId, e.getMessage(), e);
        }
    }
}

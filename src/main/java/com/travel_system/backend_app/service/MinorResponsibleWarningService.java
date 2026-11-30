package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.MinorResponsibleWarningEvent;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.enums.MinorResponsibleWarningAction;
import com.travel_system.backend_app.model.enums.MinorResponsibleWarningStage;
import com.travel_system.backend_app.projections.StudentResponsibleRequirementView;
import com.travel_system.backend_app.repository.StudentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Objects;

@Service
public class MinorResponsibleWarningService {
    private final Logger log = LoggerFactory.getLogger(MinorResponsibleWarningService.class);

    private final StudentRepository studentRepository;

    private final ApplicationEventPublisher eventPublisher;

    public MinorResponsibleWarningService(StudentRepository studentRepository, ApplicationEventPublisher eventPublisher) {
        this.studentRepository = studentRepository;
        this.eventPublisher = eventPublisher;
    }

    public void processStudentMinorAfterDecision(StudentResponsibleRequirementView candidate, MinorResponsibleWarningAction action, LocalDate calculateLimitDate) {
        // busca o estudante novamente e confirma que nada mudou
        Student student = studentRepository.findById(candidate.getStudentId()).orElse(null);

        if (student == null) {
            log.warn("[processStudentMinorAfterDecision] - estudante com o id {} não encontrado ", candidate.getStudentId());
            return;
        }

        // se tiver responsável ou o withoutResponsibleSince mudou não faz nada
        if (student.getResponsibleAdult() != null || !Objects.equals(student.getWithoutResponsibleSince(), candidate.getWithoutResponsibleSince())) {
            return;
        }

        MinorResponsibleWarningStage stage = action == MinorResponsibleWarningAction.WARN_BEFORE_BLOCK ? MinorResponsibleWarningStage.BEFORE_BLOCK : MinorResponsibleWarningStage.STARTED;

        // grava o estágio e o limitDate
        student.setMinorResponsibleWarningStage(stage);
        student.setMinorResponsibleWarnedLimitDate(calculateLimitDate);

        // publica evento para os avisos
        eventPublisher.publishEvent(new MinorResponsibleWarningEvent(student.getId(), candidate.getUserAccountId(), stage, calculateLimitDate));

    }
}

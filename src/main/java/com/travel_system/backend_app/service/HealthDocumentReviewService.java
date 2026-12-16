package com.travel_system.backend_app.service;

import com.travel_system.backend_app.config.DocumentStorageProperties;
import com.travel_system.backend_app.events.documents.HealthDocumentApprovedEvent;
import com.travel_system.backend_app.events.documents.DocumentFilesDeletionRequestedEvent;
import com.travel_system.backend_app.events.documents.HealthDocumentRejectedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.interfaces.PrivateStorageService;
import com.travel_system.backend_app.interfaces.mappers.response.DocumentResponseMapper;
import com.travel_system.backend_app.model.Document;
import com.travel_system.backend_app.model.dtos.request.DocumentRejectDTO;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.dtos.response.DocumentDownloadResponseDTO;
import com.travel_system.backend_app.model.dtos.response.DocumentResponseDTO;
import com.travel_system.backend_app.model.enums.Action;
import com.travel_system.backend_app.model.enums.DocumentCategory;
import com.travel_system.backend_app.model.enums.DocumentStatus;
import com.travel_system.backend_app.model.enums.OwnerType;
import com.travel_system.backend_app.model.enums.ResourceType;
import com.travel_system.backend_app.repository.DocumentRepository;
import com.travel_system.backend_app.repository.DriverRepository;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class HealthDocumentReviewService {

    private final DocumentRepository documentRepository;
    private final StudentRepository studentRepository;
    private final DriverRepository driverRepository;

    private final UserProfileResolver userProfileResolver;
    private final PrivateStorageService privateStorageService;
    private final SensitiveDataAccessLogService sensitiveDataAccessLogService;

    private final CustomerTimeService customerTimeService;
    private final DocumentStorageProperties documentStorageProperties;

    private final ApplicationEventPublisher eventPublisher;

    private final DocumentResponseMapper documentResponseMapper;

    public HealthDocumentReviewService(DocumentRepository documentRepository, StudentRepository studentRepository, DriverRepository driverRepository, UserProfileResolver userProfileResolver, PrivateStorageService privateStorageService, SensitiveDataAccessLogService sensitiveDataAccessLogService, CustomerTimeService customerTimeService, DocumentStorageProperties documentStorageProperties, ApplicationEventPublisher eventPublisher, DocumentResponseMapper documentResponseMapper) {
        this.documentRepository = documentRepository;
        this.studentRepository = studentRepository;
        this.driverRepository = driverRepository;
        this.userProfileResolver = userProfileResolver;
        this.privateStorageService = privateStorageService;
        this.sensitiveDataAccessLogService = sensitiveDataAccessLogService;
        this.customerTimeService = customerTimeService;
        this.documentStorageProperties = documentStorageProperties;
        this.eventPublisher = eventPublisher;
        this.documentResponseMapper = documentResponseMapper;
    }

    @Transactional(readOnly = true)
    public Page<DocumentResponseDTO> listPendingDocuments(Pageable pageable) {
        return documentRepository.findPendingHealthDocsByUploadDateAsc(DocumentStatus.PENDING_REVIEW, pageable).map(documentResponseMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public List<DocumentResponseDTO> findDocumentsByOwner(UUID ownerId) {
        return documentRepository.findAllByOwnerIdAndCategory(ownerId, DocumentCategory.HEALTH).stream().map(documentResponseMapper::toDTO).toList();
    }

    @Transactional(readOnly = true)
    public DocumentDownloadResponseDTO downloadDocument(UUID documentId) {
        UUID admId = userProfileResolver.resolveAdminForDocuments(documentId);

        Document document = documentRepository.findById(documentId)
                .filter(doc -> doc.getDocumentCategory() == DocumentCategory.HEALTH)
                .orElseThrow(() -> new DocumentNotFoundException("Documento não encontrado"));

        if (document.getDocumentStatus() == DocumentStatus.REJECTED || document.getDocumentStatus() == DocumentStatus.REPLACED) {
            throw new DocumentConflictException("Documentos reijeitados ou substituídos não podem ser baixados");
        }

        // gera url
        String url = privateStorageService.generateDownloadUrl(document.getStorageKey(), document.getOriginalFilename());

        OwnerBuilt owner;
        if (document.getStudentId() != null) {
            owner = new OwnerBuilt(OwnerType.STUDENT, document.getStudentId());
        } else {
            owner = new OwnerBuilt(OwnerType.DRIVER, document.getDriverId());
        }

        // registra acesso de dado sensível
        sensitiveDataAccessLogService.record(admId, owner, ResourceType.DOCUMENT, documentId, Action.DOWNLOAD, null);

        return new DocumentDownloadResponseDTO(url, instant().plus(documentStorageProperties.getDownloadUrlTtl()));
    }

    @Transactional
    public void approveDocument(UUID documentId) {
        UUID adminId = userProfileResolver.resolveAdminForDocuments(documentId);

        Document document = documentRepository.findByIdForUpdate(documentId)
                .filter(doc -> doc.getDocumentCategory() == DocumentCategory.HEALTH)
                .orElseThrow(() -> new DocumentNotFoundException("Documento não encontrado"));

        // exception se documento não pendente
        if (!(document.getDocumentStatus() == DocumentStatus.PENDING_REVIEW)) {
            throw new DocumentConflictException("O documento não está pendente");
        }

        // se documento já passou a validade
        LocalDate validUntil = document.getValidUntil();
        if (validUntil != null && validUntil.isBefore(customerTimeService.today())) {
            throw new DocumentConflictException("A validade do documento está expirada");
        }

        // realiza o update
        Instant reviewedAt = instant();

        document.setDocumentStatus(DocumentStatus.APPROVED);
        document.setReviewedBy(adminId);
        document.setReviewedAt(reviewedAt);

        documentRepository.save(document);

        // publica evento para notificações
        OwnerBuilt owner = toOwner(document);

        HealthDocumentApprovedEvent healthDocumentApprovedEvent = new HealthDocumentApprovedEvent(document.getId(), document.getCustomerId(), owner, adminId, reviewedAt, document.getValidUntil());

        eventPublisher.publishEvent(healthDocumentApprovedEvent);
    }

    @Transactional
    public void rejectDocument(UUID documentId, DocumentRejectDTO dto) {
        UUID adminId = userProfileResolver.resolveAdminForDocuments(documentId);

        Document document = documentRepository.findByIdForUpdate(documentId)
                .filter(doc -> doc.getDocumentCategory() == DocumentCategory.HEALTH)
                .orElseThrow(() -> new DocumentNotFoundException("Documento não encontrado"));

        // exception se documento não pendente
        if (!(document.getDocumentStatus() == DocumentStatus.PENDING_REVIEW)) {
            throw new DocumentConflictException("O documento não está pendente");
        }

        // aqui é permtido rejeitar um documento cujo prazo de validade já expirou

        // realiza o update
        Instant reviewedAt = instant();

        document.setDocumentStatus(DocumentStatus.REJECTED);
        document.setRejectionReason(dto.rejectReason());
        document.setReviewedBy(adminId);
        document.setReviewedAt(reviewedAt);

        documentRepository.save(document);

        // publica evento para notificações
        OwnerBuilt owner = toOwner(document);

        HealthDocumentRejectedEvent healthDocumentRejectedEvent = new HealthDocumentRejectedEvent(documentId, document.getCustomerId(), owner, adminId, reviewedAt);

        eventPublisher.publishEvent(healthDocumentRejectedEvent);

        /*
        * publica evento p/  documentos rejeitados q serão apagados via job com retry
        * */
        DocumentFilesDeletionRequestedEvent documentFilesDeletionRequestedEvent = new DocumentFilesDeletionRequestedEvent(List.of(document.getStorageKey()));

        eventPublisher.publishEvent(documentFilesDeletionRequestedEvent);
    }

    private OwnerBuilt toOwner(Document document) {
        return document.getStudentId() != null
                ? new OwnerBuilt(OwnerType.STUDENT, document.getStudentId())
                : new OwnerBuilt(OwnerType.DRIVER, document.getDriverId());
    }

    private Instant instant() {
        return customerTimeService.instant();
    }
}

/*
* GUIDE
* usado pelo administrador para gerenciar a parte de documentos
* */

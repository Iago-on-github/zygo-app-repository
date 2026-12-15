package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.ResponsibleLinkChangedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.interfaces.mappers.ResponsibleAdultRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.ResponsibleAdultResponseMapper;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.ResponsibleAdult;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultProfileDTO;
import com.travel_system.backend_app.model.dtos.request.CpfSearchRequestDTO;
import com.travel_system.backend_app.model.dtos.request.ResponsibleAdultUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.TransferStudentToAnotherResponsibleDTO;
import com.travel_system.backend_app.model.dtos.request.UpdateStatusDTO;
import com.travel_system.backend_app.model.dtos.response.ResponsibleAdultResponseDTO;
import com.travel_system.backend_app.model.dtos.response.StudentResponsibleAdultDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.ResponsibleAdultType;
import com.travel_system.backend_app.model.enums.StudentRelationshipType;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.ResponsibleAdultRepository;
import com.travel_system.backend_app.repository.StudentRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.Period;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static com.travel_system.backend_app.config.constants.ResponsibleAdultConstants.MAX_STUDENTS_PER_RESPONSIBLE_ADULT;
import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;

@Service
public class ResponsibleAdultService {
    private final Logger log = LoggerFactory.getLogger(ResponsibleAdultService.class);

    private final ResponsibleAdultRepository responsibleAdultRepository;
    private final UserAccountRepository userAccountRepository;
    private final CustomerRepository customerRepository;
    private final StudentRepository studentRepository;

    private final PasswordEncoder passwordEncoder;
    private final UserAccountService userAccountService;
    private final CustomerTimeService customerTimeService;

    private final ResponsibleAdultRequestMapper responsibleAdultRequestMapper;
    private final ResponsibleAdultResponseMapper responsibleAdultResponseMapper;

    private final ApplicationEventPublisher eventPublisher;

    public ResponsibleAdultService(ResponsibleAdultRepository responsibleAdultRepository, UserAccountRepository userAccountRepository, CustomerRepository customerRepository, StudentRepository studentRepository, PasswordEncoder passwordEncoder, UserAccountService userAccountService, CustomerTimeService customerTimeService, ResponsibleAdultRequestMapper responsibleAdultRequestMapper, ResponsibleAdultResponseMapper responsibleAdultResponseMapper, ApplicationEventPublisher eventPublisher) {
        this.responsibleAdultRepository = responsibleAdultRepository;
        this.userAccountRepository = userAccountRepository;
        this.customerRepository = customerRepository;
        this.studentRepository = studentRepository;
        this.passwordEncoder = passwordEncoder;
        this.userAccountService = userAccountService;
        this.customerTimeService = customerTimeService;
        this.responsibleAdultRequestMapper = responsibleAdultRequestMapper;
        this.responsibleAdultResponseMapper = responsibleAdultResponseMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public Page<ResponsibleAdultResponseDTO> getAllResponsibleAdults(String email, String name, String lastName, String neighborhood, Pageable pageable) {
        UUID customerId = getCurrentTenant();
        if (customerId == null) {
            throw new IllegalStateException("Usuário sem Customer vinculado");
        }

        String normalizedEmail = email == null ? null : email.trim().toLowerCase(Locale.ROOT);

        Pageable pageOnly = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        return responsibleAdultRepository.findAllByOptionalParameters(
                customerId,
                        blankToNull(normalizedEmail),
                        blankToNull(name),
                        blankToNull(lastName),
                        blankToNull(neighborhood),
                        pageOnly)
                .map(responsibleAdultResponseMapper::toDTO);
    }

    @Transactional(readOnly = true)
    public ResponsibleAdultResponseDTO getResponsibleAdultById(UUID responsibleAdultId) {
        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findById(responsibleAdultId)
                .orElseThrow(() -> new EntityNotFoundException("Entidade ResponsibleAdult não encontrada pelo Id: " + responsibleAdultId));

        return responsibleAdultResponseMapper.toDTO(responsibleAdult);
    }

    @Transactional(readOnly = true)
    public ResponsibleAdultResponseDTO getResponsibleAdultByCpf(CpfSearchRequestDTO dto) {
        String normalizeCpf = dto.cpf() == null ? null : dto.cpf().replaceAll("\\D", "");

        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByCpf(normalizeCpf)
                .orElseThrow(() -> new EntityNotFoundException("Usuário não encontrado."));

        return responsibleAdultResponseMapper.toDTO(responsibleAdult);
    }

    @Transactional(readOnly = true)
    public ResponsibleAdultResponseDTO getResponsibleAdultByStudentId(UUID studentId) {
        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByStudentsId(studentId)
                .orElseThrow(() -> new EntityNotFoundException("Entidade ResponsibleAdult não encontrada pelo Id do estudante: " + studentId));

        return responsibleAdultResponseMapper.toDTO(responsibleAdult);
    }

    @Transactional(readOnly = true)
    public Set<StudentResponsibleAdultDTO> getStudentsByResponsibleAdult(UUID responsibleAdultId) {
        Set<StudentResponsibleAdultDTO> studentsById = responsibleAdultRepository.findStudentsById(responsibleAdultId);

        if (studentsById.isEmpty()) {
            return Set.of();
        }

        return studentsById;
    }

    @Transactional(readOnly = true)
    public ResponsibleAdultResponseDTO getCurrentResponsibleAdult() {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Nenhum Responsável encontrado pelo Email: " + authenticatedUserEmail));

        return responsibleAdultResponseMapper.toDTO(responsibleAdult);
    }

    public ResponsibleAdult createForExistingAccount(UserAccount userAccount, UUID customerId, ResponsibleAdultProfileDTO profileDTO) {

        if (responsibleAdultRepository.existsByUserAccountIdIgnoringTenant(userAccount.getId())) {
            throw new DuplicateResourceException("Esse user já existe no sistema como um responsável");
        }

        String normalizeTelephone = normalizeTelephone(profileDTO.responsibleAdultAccept().telephone());
        if (responsibleAdultRepository.existsByTelephoneIgnoringTenant(normalizeTelephone)) {
            throw new DuplicateResourceException("O telefone informado já está em uso por outro usuário no sistema.");
        }

        String normalizeCpfField = normalizeField(profileDTO.responsibleAdultAccept().cpf());
        if (responsibleAdultRepository.existsByCpfIgnoringTenant(normalizeCpfField)) {
            throw new DuplicateResourceException("O Cpf informado já está em uso no sistema");
        }

        // validação para idade
        int responsibleYears = Period.between(profileDTO.responsibleAdultAccept().birthdate(), today()).getYears();

        if (responsibleYears < 18) {
            throw new UnderageResponsibleAdultException("O responsável deve ter 18 anos ou mais");
        }

        ResponsibleAdult responsibleAdult = responsibleAdultRequestMapper.toEntity(profileDTO);

        responsibleAdult.setTelephone(normalizeTelephone);
        responsibleAdult.setCpf(normalizeCpfField);
        responsibleAdult.setUserAccount(userAccount);
        responsibleAdult.assignCustomer(customerId);
        responsibleAdult.setStatus(GeneralStatus.ACTIVE);

        return responsibleAdultRepository.save(responsibleAdult);
    }

    @Transactional
    public ResponsibleAdultResponseDTO updateResponsibleAdult(ResponsibleAdultUpdateDTO dto) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Entidade ResponsibleAdult não encontrada pelo email: " + authenticatedUserEmail));

        if (responsibleAdult.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountModificationException("Sua conta está inativa, não é possível prosseguir");
        }

        UserAccount userAccount = responsibleAdult.getUserAccount();

        // email
        if (dto.email() != null && !dto.email().isBlank()) {
            String normalizeEmail = dto.email().toLowerCase(Locale.ROOT);

            if (!normalizeEmail.equals(responsibleAdult.getUserAccount().getEmail())) {
                if (userAccountRepository.existsByEmail(normalizeEmail)) {
                    throw new DuplicateResourceException("Já existe um usuário cadastrado com esse email.");
                }

                userAccount.setEmail(normalizeEmail);
            }
        }

        // cpf
        if (dto.cpf() != null && !dto.cpf().isBlank()) {
            String normalizeCpfField = normalizeField(dto.cpf());

            if (!normalizeCpfField.equals(responsibleAdult.getCpf())) {
                if (responsibleAdultRepository.existsByCpfIgnoringTenant(normalizeCpfField)) {
                    throw new DuplicateResourceException("Já existe um usuário cadastrado com esse cpf");
                }

                responsibleAdult.setCpf(normalizeCpfField);
            }
        }

        // telephone
        if (dto.telephone() != null && !dto.telephone().isBlank()) {
            String normalizeTelephone = normalizeTelephone(dto.telephone());

            if (!normalizeTelephone.equals(responsibleAdult.getTelephone())) {
                if (responsibleAdultRepository.existsByTelephoneIgnoringTenant(normalizeTelephone)) {
                    throw new DuplicateResourceException("Já existe um usuário cadastrado com o telefone informado");
                }

                responsibleAdult.setTelephone(normalizeTelephone);
            }
        }

        // validação da troca da data de aniversário
        if (dto.birthdate() != null) {
            int responsibleYears = Period.between(dto.birthdate(), today()).getYears();

            if (responsibleYears < 18) {
                throw new UnderageResponsibleAdultException("O responsável deve ter 18 anos ou mais");
            }
        }

        ResponsibleAdult responsibleAdultUpdated = responsibleAdultRequestMapper.toUpdate(dto, responsibleAdult);

        // atualiza senha
        if (dto.password() != null && !dto.password().isBlank()) {
            userAccountService.changePassword(userAccount, passwordEncoder.encode(dto.password()));

        }

        responsibleAdultRepository.save(responsibleAdultUpdated);

        return responsibleAdultResponseMapper.toDTO(responsibleAdultUpdated);
    }

    @Transactional
    public void updateResponsibleAdultStatus(UpdateStatusDTO dto) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Entidade ResponsibleAdult não encontrada pelo email: " + authenticatedUserEmail));

        if (responsibleAdult.getStatus() == dto.status()) {
            throw new DuplicateResourceException("ResponsibleAdult já está com o status de " + dto.status());
        }

        boolean hasMinorStudent = responsibleAdult.getStudents().stream()
                .anyMatch(s -> Period.between(s.getBirthdate(), today()).getYears() < 18);

        // válido apenas se for desativar
        if (dto.status() == GeneralStatus.INACTIVE) {
            // caso haja estudantes menores de idade vinculados e o customer exigir o vínculo não deixa desativar

            if (hasMinorStudent) {
                boolean isRequireResponsible = customerRepository.findRequireResponsibleForMinorById(responsibleAdult.getCustomerId());

                if (isRequireResponsible) {
                    throw new MinorStudentResponsibleAdultTransferRequiredException(
                            "Você possui ao menos um estudante menor de idade vinculado e o espaço exige o vínculo obrigatório de menores com responsáveis. " +
                                    "Para prosseguir, será necessário realizar o desvínculo com o menor através do processo de transferência de responsável."
                    );
                }
            }
        }

        /*
        * aqui não entra evento de limpeza de cache para restrições dos alunos ou seta withoutResponsibleSince no student
        * pq não há remoção do menor. O vínculo continua, só fica desativado caso as regras sejam atendidas.
        * */

        responsibleAdult.setStatus(dto.status());

        responsibleAdultRepository.save(responsibleAdult);
    }

    /*
     * vincular estudantes, aqui deixar a responsabildade com o responsável pelo vínculo mesmo
     * o estudante (menor) pode criar uma conta sem um responsável, no entanto, ele não poderá participar de nenhuma atividade do sistema
     * */
    @Transactional
    public void addStudentsToResponsibleAdult(StudentResponsibleAdultDTO dto) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        UUID studentId = dto.studentId();
        StudentRelationshipType studentRelationshipType = dto.studentRelationshipType();

        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Entidade ResponsibleAdult não encontrada pelo email: " + authenticatedUserEmail));

        if (responsibleAdult.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountException("O responsável autenticado está desativado no sistema");
        }

        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new EntityNotFoundException("Estudante não encontrado pelo ID: " + studentId));

        // valida mesmo customer
        validateSameCustomer(student.getCustomerId(), responsibleAdult.getCustomerId());

        // obriga existir data de nascimento para que, caso a regra de requerimento de responsável p/ estudnates menores esteja ativada
        // um estudante menor tenha que realizar o vínculo
        if (student.getBirthdate() == null) {
            throw new IllegalStateException("O estudante não possui data de nascimento cadastrada");
        }

        if (student.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountException("O estudante informado está desativado no sistema");
        }

        ResponsibleAdult responsibleAdultByStudent = student.getResponsibleAdult();

        // verifica se o estudante já não está vinculado com um responsável
        if (responsibleAdultByStudent != null) {
            throw new StudentAlreadyHasResponsibleAdultException("O estudante ja possui um responsável vínculado");
        }

        long currentStudents = studentRepository.countByResponsibleAdultId(responsibleAdult.getId());

        // verifica quantidade máxima de alunos
        if (currentStudents >= studentLinkToResponsibleLimit(student.getCustomerId())) {
            throw new ResponsibleAdultStudentLimitExceededException("O responsável atingiu a quantidade máxima permitida de estudantes");
        }

        responsibleAdult.addStudent(student);
        student.setStudentRelationshipType(studentRelationshipType);
        student.setWithoutResponsibleSince(null);

        // publica evento para limpeza de cache remanescente do serviço de restrições
        eventPublisher.publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));

        responsibleAdultRepository.save(responsibleAdult);
    }

    /*
    * transfere estudantes menores de idade para outro responsável
    * remove o relacionamento do estudante com o responsável atual e o realiza o vínculo com o novo responsável
    * */
    @Transactional
    public void transferStudentToAnotherResponsible(TransferStudentToAnotherResponsibleDTO dto, UUID studentIdToTransfer) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        UUID newResponsibleAdultId = dto.newResponsibleAdultId();
        StudentRelationshipType studentRelationshipType = dto.relationshipType();
        ResponsibleAdultType responsibleAdultType = dto.responsibleAdultType();

        ResponsibleAdult currentResponsibleAdult = responsibleAdultRepository.findByEmail(authenticatedUserEmail)
                        .orElseThrow(() -> new EntityNotFoundException("ResponsibleAdult não encontrado para o usuário autenticado"));

        if (currentResponsibleAdult.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountException("O responsável autenticado está desativado no sistema");
        }

        // busca o estudante para ser transferido
        Student student = studentRepository.findById(studentIdToTransfer)
                .orElseThrow(() -> new EntityNotFoundException("Student não encontrado pelo ID: " + studentIdToTransfer));

        int studentAge = Period.between(student.getBirthdate(), today()).getYears();

        ResponsibleAdult studentCurrentResponsibleAdult = student.getResponsibleAdult();

        // verifica se o student está vinculado ao responsável autenticiado
        if (studentCurrentResponsibleAdult == null || !studentCurrentResponsibleAdult.getId().equals(currentResponsibleAdult.getId())) {
            throw new StudentNotAssociatedWithResponsibleAdultException("O estudante informado não está vinculado ao responsável autenticado");
        }

        if (studentAge >= 18) {
            throw new IllegalArgumentException("Operação permitida apenas para estudantes menores de idade.");
        }

        // caso o estudante seja menor

        ResponsibleAdult newResponsibleAdult = responsibleAdultRepository.findById(newResponsibleAdultId)
                .orElseThrow(() -> new EntityNotFoundException("ResponsibleAdult não encontrado pelo ID: " + newResponsibleAdultId));

        validateSameCustomer(student.getCustomerId(), newResponsibleAdult.getCustomerId());

        if (currentResponsibleAdult.getId().equals(newResponsibleAdult.getId())) {
            throw new CannotTransferStudentToSameResponsibleAdultException("Não é possível transferir o estudante para o mesmo responsável");
        }

        if (newResponsibleAdult.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountException("O novo responsável está desativado no sistema");
        }

        long currentStudents = studentRepository.countByResponsibleAdultId(newResponsibleAdult.getId());

        // verifica quantidade máxima de alunos
        if (currentStudents >= studentLinkToResponsibleLimit(student.getCustomerId())) {
            throw new ResponsibleAdultStudentLimitExceededException("O responsável atingiu a quantidade máxima permitida de estudantes");
        }

        // remove do atual
        currentResponsibleAdult.removeStudent(student);

        // adciona o novo
        newResponsibleAdult.addStudent(student);
        student.setStudentRelationshipType(studentRelationshipType);

        newResponsibleAdult.setResponsibleAdultType(responsibleAdultType);

        student.setWithoutResponsibleSince(null);

        studentRepository.save(student);
        responsibleAdultRepository.save(newResponsibleAdult);

        // publica evento para limpeza de cache remanescente do serviço de restrições
        eventPublisher.publishEvent(new ResponsibleLinkChangedEvent(student.getId(), student.getCustomerId()));
    }

    // desvincular estudantes = mesma lógica acima caso seja menor
    @Transactional
    public void removeStudent(UUID studentId) {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        ResponsibleAdult responsibleAdult = responsibleAdultRepository.findByEmail(authenticatedUserEmail)
                .orElseThrow(() -> new EntityNotFoundException("Entidade ResponsibleAdult não encontrada pelo email: " + authenticatedUserEmail));

        if (responsibleAdult.getStatus() == GeneralStatus.INACTIVE) {
            throw new InactiveAccountException("O responsável autenticado está desativado no sistema");
        }

        Student student = studentRepository.findById(studentId)
                .orElseThrow(() -> new EntityNotFoundException("Estudante não encontrado pelo ID: " + studentId));

        // valida mesmo customer
        validateSameCustomer(student.getCustomerId(), responsibleAdult.getCustomerId());

        int studentAge = Period.between(student.getBirthdate(), today()).getYears();

        ResponsibleAdult responsibleAdultByStudent = student.getResponsibleAdult();

        // verifica se o estudante não está vinculado com o responsável
        if (responsibleAdultByStudent == null || !responsibleAdultByStudent.getId().equals(responsibleAdult.getId())) {
            throw new StudentNotAssociatedWithResponsibleAdultException("O estudante informado não está vinculado ao responsável autenticado");
        }

        boolean requireResponsibleForMinors = customerRepository.findRequireResponsibleForMinorById(student.getCustomerId());

        if (studentAge < 18 && requireResponsibleForMinors) {
            throw new MinorStudentResponsibleAdultTransferRequiredException("Não é possível seguir com a operação, é necessário vincular um novo responsável ao estudante menor de idade.");
        }

        responsibleAdult.removeStudent(student);

        student.setWithoutResponsibleSince(today());

        // publica evento para limpeza de cache remanescente do serviço de restrições
        eventPublisher.publishEvent(new ResponsibleLinkChangedEvent(studentId, student.getCustomerId()));

        responsibleAdultRepository.save(responsibleAdult);
    }

    private void validateSameCustomer(UUID customerOne, UUID customerTwo) {
        if (!customerOne.equals(customerTwo)) {
            throw new CustomerMismatchException("Divergência entre customer identificada entre as entidades.");
        }
    }

    private long studentLinkToResponsibleLimit(UUID customerId) {
        Customer customer = customerRepository.findById(customerId).orElseThrow(() -> new CustomerNotFoundException("Customer não encontrado"));

        return customer.getPlan().getMaxStudentsPerResponsible();
    }

    private LocalDate today() {
        return customerTimeService.today();
    }

    // "123.456.789-00" e "12345678900" viram o mesmo valor
    private String normalizeField(String field) {
        return field == null ? null : field.replaceAll("\\D", "");
    }

    // remove caracteres não numéricos e normaliza para o formato E.164 brasileiro (+55 + DDD + número)
    private String normalizeTelephone(String telephone) {
        if (telephone == null || telephone.isBlank()) return null;

        String digits = telephone.replaceAll("\\D", "");

        // já informado com o código do país (55 + DDD + número)
        if (digits.startsWith("55") && digits.length() > 11) {
            return "+" + digits;
        }

        return "+55" + digits;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}

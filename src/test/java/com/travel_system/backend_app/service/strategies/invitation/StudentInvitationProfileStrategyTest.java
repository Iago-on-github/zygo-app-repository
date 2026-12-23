package com.travel_system.backend_app.service.strategies.invitation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.exceptions.EntityLimitExceededException;
import com.travel_system.backend_app.exceptions.InvitationExpiredException;
import com.travel_system.backend_app.exceptions.UserNotInvitableException;
import com.travel_system.backend_app.interfaces.ProfileCreator;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Invitation;
import com.travel_system.backend_app.model.Student;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.InvitationAcceptResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentInvitationRequestDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentProfileDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.request.StudentInstitutionRequestDTO;
import com.travel_system.backend_app.model.dtos.response.InvitationResponseDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InvitationStatus;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.service.InvitationService;
import com.travel_system.backend_app.service.StudentService;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentInvitationProfileStrategyTest {

    @BeforeEach
    void setUp() {
        invitation = new Invitation(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "lucas.almeida@example.com",
                TargetUserType.STUDENT,
                InvitationStatus.PENDING,
                "{\"studentShifts\":[\"MORNING\",\"AFTERNOON\"]}",
                "hash-token-convite",
                UUID.randomUUID(),
                Instant.now().plus(7, ChronoUnit.DAYS),
                Instant.now(),
                null,
                0L
        );
        invitation.assignCustomer(UUID.randomUUID());

        userAccount = new UserAccount(
                invitation.getInvitedUserAccountId(),
                invitation.getInvitedIdentifier(),
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.UNASSIGNED,
                true,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS),
                LocalDate.now().minusDays(30),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                null
        );

        student = new Student(
                UUID.randomUUID(),
                userAccount,
                "Lucas",
                "Almeida",
                "+5575991122334",
                new Address(
                        UUID.randomUUID(),
                        "Rua das Acácias",
                        250,
                        "Centro",
                        "Feira de Santana",
                        "44001000",
                        "Casa 02"
                ),
                "39053344705",
                null,
                LocalDate.of(2004, 3, 18),
                GeneralStatus.ACTIVE,
                null,
                null,
                null,
                null,
                Instant.now(),
                Instant.now(),
                null,
                null
        );
        student.setStudentShift(new HashSet<>(Set.of(Shift.MORNING, Shift.AFTERNOON)));
        student.assignCustomer(invitation.getCustomerId());

        studentInvitationDTO = new StudentInvitationDTO(Set.of(Shift.MORNING, Shift.AFTERNOON));

        studentInvitationRequestDTO = new StudentInvitationRequestDTO(
                "lucas.almeida@example.com",
                studentInvitationDTO
        );

        addressRequestDTO = new AddressRequestDTO(
                "Rua das Acácias",
                250,
                "Centro",
                "Feira de Santana",
                "44001000",
                "Casa 02"
        );

        studentInstitutionRequestDTO = new StudentInstitutionRequestDTO(
                UUID.randomUUID(),
                Set.of(UUID.randomUUID()),
                "2026100123"
        );

        studentAcceptDTO = new StudentAcceptDTO(
                "Lucas",
                "Almeida",
                "39053344705",
                "75991122334",
                LocalDate.of(2004, 3, 18),
                addressRequestDTO,
                studentInstitutionRequestDTO
        );

        studentProfileDTO = new StudentProfileDTO(studentInvitationDTO, studentAcceptDTO);

        invitationResponseDTO = new InvitationResponseDTO(
                invitation.getId(),
                invitation.getInvitedUserAccountId(),
                invitation.getInvitedIdentifier(),
                invitation.getTargetUserType(),
                invitation.getInvitationStatus(),
                invitation.getInvitedBy(),
                "Maria Oliveira",
                invitation.getExpiresAt(),
                invitation.getCreatedAt(),
                invitation.getRespondedAt()
        );

        invitationAcceptResponseDTO = new InvitationAcceptResponseDTO(
                "access-token",
                "refresh-token",
                UserAccountType.STUDENT,
                student.getId(),
                invitation.getCustomerId(),
                invitation.getInvitedBy(),
                "Prefeitura de Feira de Santana",
                GeneralStatus.ACTIVE
        );
    }

    @InjectMocks
    private StudentInvitationProfileStrategy strategy;

    @Mock
    private StudentService studentService;
    @Mock
    private InvitationService invitationService;

    @Mock
    private ObjectMapper objectMapper;

    @Spy
    private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Invitation invitation;
    private UserAccount userAccount;
    private Student student;

    private InvitationResponseDTO invitationResponseDTO;
    private InvitationAcceptResponseDTO invitationAcceptResponseDTO;

    private StudentInvitationRequestDTO studentInvitationRequestDTO;
    private StudentInvitationDTO studentInvitationDTO;
    private StudentAcceptDTO studentAcceptDTO;
    private StudentProfileDTO studentProfileDTO;
    private AddressRequestDTO addressRequestDTO;
    private StudentInstitutionRequestDTO studentInstitutionRequestDTO;

    @Nested
    class sendStudentInvitation {

        @Test
        @DisplayName("deve delegar ao invitation service com o email e os dados de invite")
        void shouldDelegateToInvitationServiceWithEmailAndInvitationData() {
            when(invitationService.sendInvitation(studentInvitationRequestDTO.email(), studentInvitationRequestDTO.profileData()))
                    .thenReturn(invitationResponseDTO);

            InvitationResponseDTO result = strategy.sendStudentInvitation(studentInvitationRequestDTO);

            assertEquals(invitationResponseDTO, result);

            verify(invitationService, times(1)).sendInvitation(studentInvitationRequestDTO.email(), studentInvitationRequestDTO.profileData());
        }

        @Test
        @DisplayName("deve propagar a exception que vem do service de invites")
        void shouldPropagateExceptionFromInvitationService() {
            UserNotInvitableException exception = new UserNotInvitableException("Não foi possível convidar este usuário");

            when(invitationService.sendInvitation(studentInvitationRequestDTO.email(), studentInvitationRequestDTO.profileData()))
                    .thenThrow(exception);

            UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> strategy.sendStudentInvitation(studentInvitationRequestDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).sendInvitation(studentInvitationRequestDTO.email(), studentInvitationRequestDTO.profileData());
        }
    }

    @Nested
    class acceptStudentInvitation {

        @Test
        @DisplayName("deve delegar para o service de invitation com o ID e o tipo correto")
        void shouldDelegateWithInvitationIdAndStudentType() {
            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), any(ProfileCreator.class)))
                    .thenReturn(invitationAcceptResponseDTO);

            InvitationAcceptResponseDTO result = strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

            assertEquals(invitationAcceptResponseDTO, result);

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), any(ProfileCreator.class));
        }

        @Test
        @DisplayName("deve propagar a exception que vem do service de invites")
        void shouldPropagateExceptionFromInvitationService() {
            InvitationExpiredException exception = new InvitationExpiredException("O convite expirou");

            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), any(ProfileCreator.class)))
                    .thenThrow(exception);

            InvitationExpiredException ex = assertThrows(InvitationExpiredException.class, () -> strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), any(ProfileCreator.class));
            verifyNoInteractions(studentService);
        }
    }

    @Nested
    class ProfileCreatorTests {

        @Nested
        @DisplayName("cenários de sucesso")
        class successCases {

            @Test
            @DisplayName("deve criar o student com os dados do invite e do accept")
            void shouldCreateStudentFromInvitationAndAcceptData() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), any(StudentProfileDTO.class)))
                        .thenReturn(student);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<StudentProfileDTO> profileDTOArgCaptor = ArgumentCaptor.forClass(StudentProfileDTO.class);
                verify(studentService, times(1)).createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), profileDTOArgCaptor.capture());

                StudentProfileDTO capturedValue = profileDTOArgCaptor.getValue();

                assertEquals(studentInvitationDTO, capturedValue.studentInvitation());
                assertEquals(studentAcceptDTO, capturedValue.studentAccept());
            }

            @Test
            @DisplayName("deve usar o customerId do convite ao criar o student")
            void shouldUseCustomerIdFromInvitation() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(eq(userAccount), any(UUID.class), eq(studentProfileDTO)))
                        .thenReturn(student);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UUID> customerIdArgCaptor = ArgumentCaptor.forClass(UUID.class);
                verify(studentService, times(1)).createForExistingAccount(eq(userAccount), customerIdArgCaptor.capture(), eq(studentProfileDTO));

                assertEquals(invitation.getCustomerId(), customerIdArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve repassar para o service a mesma conta autenticada recebida no accept")
            void shouldPassAuthenticatedUserAccountToService() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(any(UserAccount.class), eq(invitation.getCustomerId()), eq(studentProfileDTO)))
                        .thenReturn(student);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UserAccount> userAccountArgCaptor = ArgumentCaptor.forClass(UserAccount.class);
                verify(studentService, times(1)).createForExistingAccount(userAccountArgCaptor.capture(), eq(invitation.getCustomerId()), eq(studentProfileDTO));

                assertSame(userAccount, userAccountArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve retornar o ID do student criado")
            void shouldReturnCreatedStudentId() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(userAccount, invitation.getCustomerId(), studentProfileDTO))
                        .thenReturn(student);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                UUID profileId = profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                assertEquals(student.getId(), profileId);
            }

            @Test
            @DisplayName("deve criar o student mesmo sem endereço e instituição, que são opcionais no aceite")
            void shouldCreateStudentWhenAddressAndInstitutionAreNotInformed() throws JsonProcessingException {
                StudentAcceptDTO acceptWithoutOptionalData = new StudentAcceptDTO(
                        studentAcceptDTO.name(),
                        studentAcceptDTO.lastName(),
                        studentAcceptDTO.cpf(),
                        studentAcceptDTO.telephone(),
                        studentAcceptDTO.birthdate(),
                        null,
                        null
                );
                StudentProfileDTO expectedProfileDTO = new StudentProfileDTO(studentInvitationDTO, acceptWithoutOptionalData);

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(userAccount, invitation.getCustomerId(), expectedProfileDTO))
                        .thenReturn(student);

                strategy.acceptStudentInvitation(invitation.getId(), acceptWithoutOptionalData);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                UUID profileId = profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                assertEquals(student.getId(), profileId);

                verify(studentService, times(1)).createForExistingAccount(userAccount, invitation.getCustomerId(), expectedProfileDTO);
            }
        }

        @Nested
        @DisplayName("cenários de erro dos dados de convite")
        class failureInviteCases {

            @Test
            @DisplayName("deve lançar exception quando o profileData for um JSON inválido")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsInvalidJson() throws JsonProcessingException {
                String invalidProfileData = "{\"studentShifts\":[\"MORNING\"]";
                invitation.setProfileData(invalidProfileData);

                when(objectMapper.readValue(invalidProfileData, StudentInvitationDTO.class))
                        .thenThrow(JsonProcessingException.class);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(JsonProcessingException.class, ex.getCause());

                verifyNoInteractions(studentService);
            }

            @Test
            @DisplayName("deve lançar exception quando o profileData for null")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsNull() throws JsonProcessingException {
                invitation.setProfileData(null);

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class))
                        .thenThrow(IllegalArgumentException.class);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(IllegalArgumentException.class, ex.getCause());

                verifyNoInteractions(studentService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do convite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenInvitationDataIsInvalid() throws JsonProcessingException {
                StudentInvitationDTO invalidInvitationDTO = new StudentInvitationDTO(Set.of());

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("studentInvitation.studentShifts"), invalidFields);

                verifyNoInteractions(studentService);
            }
        }

        @Nested
        @DisplayName("cenários de erro dos dados de aceite")
        class failureAcceptCases {

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do aceite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenAcceptDataIsInvalid() throws JsonProcessingException {
                StudentAcceptDTO invalidAcceptDTO = new StudentAcceptDTO(
                        "adm",
                        studentAcceptDTO.lastName(),
                        studentAcceptDTO.cpf(),
                        "7599",
                        studentAcceptDTO.birthdate(),
                        addressRequestDTO,
                        studentInstitutionRequestDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);

                strategy.acceptStudentInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("studentAccept.name", "studentAccept.telephone"), invalidFields);

                verifyNoInteractions(studentService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a data de nascimento não for informada")
            void shouldThrowConstraintViolationExceptionWhenBirthdateIsMissing() throws JsonProcessingException {
                StudentAcceptDTO invalidAcceptDTO = new StudentAcceptDTO(
                        studentAcceptDTO.name(),
                        studentAcceptDTO.lastName(),
                        studentAcceptDTO.cpf(),
                        studentAcceptDTO.telephone(),
                        null,
                        addressRequestDTO,
                        studentInstitutionRequestDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);

                strategy.acceptStudentInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("studentAccept.birthdate"), invalidFields);

                verifyNoInteractions(studentService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a data de nascimento não estiver no passado")
            void shouldThrowConstraintViolationExceptionWhenBirthdateIsNotInPast() throws JsonProcessingException {
                StudentAcceptDTO invalidAcceptDTO = new StudentAcceptDTO(
                        studentAcceptDTO.name(),
                        studentAcceptDTO.lastName(),
                        studentAcceptDTO.cpf(),
                        studentAcceptDTO.telephone(),
                        LocalDate.now(),
                        addressRequestDTO,
                        studentInstitutionRequestDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);

                strategy.acceptStudentInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("studentAccept.birthdate"), invalidFields);

                verifyNoInteractions(studentService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados da instituição forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenInstitutionDataIsInvalid() throws JsonProcessingException {
                StudentInstitutionRequestDTO invalidInstitutionDTO = new StudentInstitutionRequestDTO(null, Set.of(), " ");
                StudentAcceptDTO invalidAcceptDTO = new StudentAcceptDTO(
                        studentAcceptDTO.name(),
                        studentAcceptDTO.lastName(),
                        studentAcceptDTO.cpf(),
                        studentAcceptDTO.telephone(),
                        studentAcceptDTO.birthdate(),
                        addressRequestDTO,
                        invalidInstitutionDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);

                strategy.acceptStudentInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of(
                        "studentAccept.studentInstitutionRequest.institutionId",
                        "studentAccept.studentInstitutionRequest.courseIds",
                        "studentAccept.studentInstitutionRequest.poolOfEnrollment"
                ), invalidFields);

                verifyNoInteractions(studentService);
            }

            @Test
            @DisplayName("deve reportar de uma só vez todas as violações do convite e do aceite")
            void shouldReportAllViolationsAtOnce() throws JsonProcessingException {
                StudentInvitationDTO invalidInvitationDTO = new StudentInvitationDTO(Set.of());
                StudentAcceptDTO invalidAcceptDTO = new StudentAcceptDTO(
                        "adm",
                        "sobrenome longo",
                        "123",
                        "7599",
                        LocalDate.now().plusDays(1),
                        new AddressRequestDTO(
                                "Rua",
                                250,
                                "Centro",
                                "Feira de Santana",
                                "44001000",
                                "Casa 02"
                        ),
                        new StudentInstitutionRequestDTO(null, Set.of(), " ")
                );

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                strategy.acceptStudentInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(10, ex.getConstraintViolations().size());
                assertEquals(Set.of(
                        "studentInvitation.studentShifts",
                        "studentAccept.name",
                        "studentAccept.lastName",
                        "studentAccept.cpf",
                        "studentAccept.telephone",
                        "studentAccept.birthdate",
                        "studentAccept.addressRequest.street",
                        "studentAccept.studentInstitutionRequest.institutionId",
                        "studentAccept.studentInstitutionRequest.courseIds",
                        "studentAccept.studentInstitutionRequest.poolOfEnrollment"
                ), invalidFields);

                verifyNoInteractions(studentService);
            }
        }

        @Nested
        @DisplayName("cenários de erro vindos do service")
        class failureServiceCases {

            @Test
            @DisplayName("deve propagar a exception quando o student já existir no sistema")
            void shouldPropagateDuplicateResourceExceptionFromService() throws JsonProcessingException {
                DuplicateResourceException exception = new DuplicateResourceException("O número de CPF informado já está vinculado a outra conta.");

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(userAccount, invitation.getCustomerId(), studentProfileDTO))
                        .thenThrow(exception);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> creator.create(invitation, userAccount));

                assertSame(exception, ex);

                verify(studentService, times(1)).createForExistingAccount(userAccount, invitation.getCustomerId(), studentProfileDTO);
            }

            @Test
            @DisplayName("deve propagar a exception quando o limite de students do plano for atingido")
            void shouldPropagateEntityLimitExceededExceptionFromService() throws JsonProcessingException {
                EntityLimitExceededException exception = new EntityLimitExceededException("O limite de cadastro para Estudantes no seu plano foi atingido.");

                when(objectMapper.readValue(invitation.getProfileData(), StudentInvitationDTO.class)).thenReturn(studentInvitationDTO);
                when(studentService.createForExistingAccount(userAccount, invitation.getCustomerId(), studentProfileDTO))
                        .thenThrow(exception);

                strategy.acceptStudentInvitation(invitation.getId(), studentAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.STUDENT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class, () -> creator.create(invitation, userAccount));

                assertSame(exception, ex);

                verify(studentService, times(1)).createForExistingAccount(userAccount, invitation.getCustomerId(), studentProfileDTO);
            }
        }
    }
}

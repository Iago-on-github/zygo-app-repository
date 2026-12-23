package com.travel_system.backend_app.service.strategies.invitation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.exceptions.UnderageResponsibleAdultException;
import com.travel_system.backend_app.exceptions.UserNotInvitableException;
import com.travel_system.backend_app.interfaces.ProfileCreator;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Invitation;
import com.travel_system.backend_app.model.ResponsibleAdult;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.InvitationAcceptResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleAdultProfileDTO;
import com.travel_system.backend_app.model.dtos.invitation.responsible.ResponsibleInvitationRequestDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.response.InvitationResponseDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InvitationStatus;
import com.travel_system.backend_app.model.enums.ResponsibleAdultType;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.service.InvitationService;
import com.travel_system.backend_app.service.ResponsibleAdultService;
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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResponsibleInvitationProfileStrategyTest {

    @BeforeEach
    void setUp() {
        invitation = new Invitation(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "mariana.almeida@example.com",
                TargetUserType.RESPONSIBLE_ADULT,
                InvitationStatus.PENDING,
                "{\"responsibleAdultType\":\"LEGAL_RESPONSIBLE\"}",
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

        responsibleAdult = new ResponsibleAdult(
                UUID.randomUUID(),
                userAccount,
                "Mariana",
                "Almeida",
                "52998224725",
                "+5575998877665",
                new Address(
                        UUID.randomUUID(),
                        "Rua das Acácias",
                        250,
                        "Centro",
                        "Feira de Santana",
                        "44001000",
                        "Casa 02"
                ),
                ResponsibleAdultType.LEGAL_RESPONSIBLE,
                null,
                LocalDate.of(1982, 7, 9),
                GeneralStatus.ACTIVE,
                Instant.now(),
                Instant.now(),
                null
        );
        responsibleAdult.assignCustomer(invitation.getCustomerId());

        responsibleAdultInvitationDTO = new ResponsibleAdultInvitationDTO(ResponsibleAdultType.LEGAL_RESPONSIBLE);

        responsibleInvitationRequestDTO = new ResponsibleInvitationRequestDTO(
                "mariana.almeida@example.com",
                responsibleAdultInvitationDTO
        );

        addressRequestDTO = new AddressRequestDTO(
                "Rua das Acácias",
                250,
                "Centro",
                "Feira de Santana",
                "44001000",
                "Casa 02"
        );

        responsibleAdultAcceptDTO = new ResponsibleAdultAcceptDTO(
                "Mariana",
                "Almeida",
                "52998224725",
                "75998877665",
                LocalDate.of(1982, 7, 9),
                addressRequestDTO
        );

        responsibleAdultProfileDTO = new ResponsibleAdultProfileDTO(responsibleAdultInvitationDTO, responsibleAdultAcceptDTO);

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
                UserAccountType.RESPONSIBLE_ADULT,
                responsibleAdult.getId(),
                invitation.getCustomerId(),
                invitation.getInvitedBy(),
                "Prefeitura de Feira de Santana",
                GeneralStatus.ACTIVE
        );
    }

    @InjectMocks
    private ResponsibleInvitationProfileStrategy strategy;

    @Mock
    private ResponsibleAdultService responsibleAdultService;
    @Mock
    private InvitationService invitationService;

    @Mock
    private ObjectMapper objectMapper;

    @Spy
    private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Invitation invitation;
    private UserAccount userAccount;
    private ResponsibleAdult responsibleAdult;

    private InvitationResponseDTO invitationResponseDTO;
    private InvitationAcceptResponseDTO invitationAcceptResponseDTO;

    private ResponsibleInvitationRequestDTO responsibleInvitationRequestDTO;
    private ResponsibleAdultInvitationDTO responsibleAdultInvitationDTO;
    private ResponsibleAdultAcceptDTO responsibleAdultAcceptDTO;
    private ResponsibleAdultProfileDTO responsibleAdultProfileDTO;
    private AddressRequestDTO addressRequestDTO;

    @Nested
    class sendResponsibleAdultInvitation {

        @Test
        void shouldDelegateToInvitationServiceWithEmailAndInvitationData() {
            when(invitationService.sendInvitation(responsibleInvitationRequestDTO.email(), responsibleInvitationRequestDTO.responsibleAdultInvitation()))
                    .thenReturn(invitationResponseDTO);

            InvitationResponseDTO result = strategy.sendResponsibleAdultInvitation(responsibleInvitationRequestDTO);
            
            assertNotNull(result);

            verify(invitationService, times(1)).sendInvitation(responsibleInvitationRequestDTO.email(), responsibleInvitationRequestDTO.responsibleAdultInvitation());
        }

        @Test
        void shouldPropagateExceptionFromInvitationService() {
            UserNotInvitableException exception = new UserNotInvitableException("Não foi possível convidar este usuário");

            when(invitationService.sendInvitation(responsibleInvitationRequestDTO.email(), responsibleInvitationRequestDTO.responsibleAdultInvitation()))
                    .thenThrow(exception);

            UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> strategy.sendResponsibleAdultInvitation(responsibleInvitationRequestDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).sendInvitation(responsibleInvitationRequestDTO.email(), responsibleInvitationRequestDTO.responsibleAdultInvitation());
        }
    }

    @Nested
    class acceptResponsibleAdultInvitation {

        @Test
        void shouldDelegateWithInvitationIdAndResponsibleAdultType() {
            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), any(ProfileCreator.class)))
                    .thenReturn(invitationAcceptResponseDTO);

            InvitationAcceptResponseDTO result = strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

            assertNotNull(result);

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), any(ProfileCreator.class));
        }

        @Test
        void shouldPropagateExceptionFromInvitationService() {
            UserNotInvitableException exception = new UserNotInvitableException("Não foi possível convidar este usuário");

            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), any(ProfileCreator.class)))
                    .thenThrow(exception);

            UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), any(ProfileCreator.class));
        }
    }

    @Nested
    class ProfileCreatorTests {

        @Nested
        @DisplayName("cenários de sucesso")
        class successCases {

            @Test
            @DisplayName("deve criar o responsible adult com os dados do invite e do accept")
            void shouldCreateResponsibleAdultFromInvitationAndAcceptData() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);
                when(responsibleAdultService.createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), any(ResponsibleAdultProfileDTO.class)))
                        .thenReturn(responsibleAdult);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<ResponsibleAdultProfileDTO> profileDTOArgCaptor = ArgumentCaptor.forClass(ResponsibleAdultProfileDTO.class);
                verify(responsibleAdultService, times(1)).createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), profileDTOArgCaptor.capture());

                ResponsibleAdultProfileDTO capturedValue = profileDTOArgCaptor.getValue();

                assertEquals(responsibleAdultInvitationDTO, capturedValue.responsibleAdultInvitation());
                assertEquals(responsibleAdultAcceptDTO, capturedValue.responsibleAdultAccept());
            }

            @Test
            @DisplayName("deve usar o customerId do convite ao criar o responsible adult")
            void shouldUseCustomerIdFromInvitation() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);
                when(responsibleAdultService.createForExistingAccount(eq(userAccount), any(UUID.class), eq(responsibleAdultProfileDTO)))
                        .thenReturn(responsibleAdult);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UUID> customerIdArgCaptor = ArgumentCaptor.forClass(UUID.class);
                verify(responsibleAdultService, times(1)).createForExistingAccount(eq(userAccount), customerIdArgCaptor.capture(), eq(responsibleAdultProfileDTO));

                assertEquals(invitation.getCustomerId(), customerIdArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve repassar para o service a mesma conta autenticada recebida no accept")
            void shouldPassAuthenticatedUserAccountToService() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);
                when(responsibleAdultService.createForExistingAccount(any(UserAccount.class), eq(invitation.getCustomerId()), eq(responsibleAdultProfileDTO)))
                        .thenReturn(responsibleAdult);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UserAccount> userAccountArgCaptor = ArgumentCaptor.forClass(UserAccount.class);
                verify(responsibleAdultService, times(1)).createForExistingAccount(userAccountArgCaptor.capture(), eq(invitation.getCustomerId()), eq(responsibleAdultProfileDTO));

                assertSame(userAccount, userAccountArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve retornar o ID do responsible adult criado")
            void shouldReturnCreatedResponsibleAdultId() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);
                when(responsibleAdultService.createForExistingAccount(userAccount, invitation.getCustomerId(), responsibleAdultProfileDTO))
                        .thenReturn(responsibleAdult);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                UUID profileId = profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                assertEquals(responsibleAdult.getId(), profileId);
            }
        }

        @Nested
        @DisplayName("cenários de erro dos dados de convite")
        class failureInviteCases {

            @Test
            @DisplayName("deve lançar exception quando o profileData for um JSON inválido")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsInvalidJson() throws JsonProcessingException {
                String invalidProfileData = "{\"responsibleAdultType\":\"LEGAL_RESPONSIBLE\"";
                invitation.setProfileData(invalidProfileData);

                when(objectMapper.readValue(invalidProfileData, ResponsibleAdultInvitationDTO.class))
                        .thenThrow(JsonProcessingException.class);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(JsonProcessingException.class, ex.getCause());

                verifyNoInteractions(responsibleAdultService);
            }

            @Test
            @DisplayName("deve lançar exception quando o profileData for null")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsNull() throws JsonProcessingException {
                invitation.setProfileData(null);

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class))
                        .thenThrow(IllegalArgumentException.class);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(IllegalArgumentException.class, ex.getCause());

                verifyNoInteractions(responsibleAdultService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do convite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenInvitationDataIsInvalid() throws JsonProcessingException {
                ResponsibleAdultInvitationDTO invalidInvitationDTO = new ResponsibleAdultInvitationDTO(null);

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("responsibleAdultInvitation.responsibleAdultType"), invalidFields);

                verifyNoInteractions(responsibleAdultService);
            }
        }

        @Nested
        @DisplayName("cenários de erro dos dados de aceite")
        class failureAcceptCases {

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do aceite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenAcceptDataIsInvalid() throws JsonProcessingException {
                ResponsibleAdultAcceptDTO invalidAcceptDTO = new ResponsibleAdultAcceptDTO(
                        "adm",
                        responsibleAdultAcceptDTO.lastName(),
                        responsibleAdultAcceptDTO.cpf(),
                        "7599",
                        responsibleAdultAcceptDTO.birthdate(),
                        addressRequestDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("responsibleAdultAccept.name", "responsibleAdultAccept.telephone"), invalidFields);

                verifyNoInteractions(responsibleAdultService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando o endereço não for informado")
            void shouldThrowConstraintViolationExceptionWhenAddressIsMissing() throws JsonProcessingException {
                ResponsibleAdultAcceptDTO invalidAcceptDTO = new ResponsibleAdultAcceptDTO(
                        responsibleAdultAcceptDTO.name(),
                        responsibleAdultAcceptDTO.lastName(),
                        responsibleAdultAcceptDTO.cpf(),
                        responsibleAdultAcceptDTO.telephone(),
                        responsibleAdultAcceptDTO.birthdate(),
                        null
                );

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("responsibleAdultAccept.addressRequest"), invalidFields);

                verifyNoInteractions(responsibleAdultService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a data de nascimento não estiver no passado")
            void shouldThrowConstraintViolationExceptionWhenBirthdateIsNotInPast() throws JsonProcessingException {
                ResponsibleAdultAcceptDTO invalidAcceptDTO = new ResponsibleAdultAcceptDTO(
                        responsibleAdultAcceptDTO.name(),
                        responsibleAdultAcceptDTO.lastName(),
                        responsibleAdultAcceptDTO.cpf(),
                        responsibleAdultAcceptDTO.telephone(),
                        LocalDate.now(),
                        addressRequestDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("responsibleAdultAccept.birthdate"), invalidFields);

                verifyNoInteractions(responsibleAdultService);
            }

            @Test
            @DisplayName("deve reportar de uma só vez todas as violações do convite e do aceite")
            void shouldReportAllViolationsAtOnce() throws JsonProcessingException {
                ResponsibleAdultInvitationDTO invalidInvitationDTO = new ResponsibleAdultInvitationDTO(null);
                ResponsibleAdultAcceptDTO invalidAcceptDTO = new ResponsibleAdultAcceptDTO(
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
                        )
                );

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(7, ex.getConstraintViolations().size());
                assertEquals(Set.of(
                        "responsibleAdultInvitation.responsibleAdultType",
                        "responsibleAdultAccept.name",
                        "responsibleAdultAccept.lastName",
                        "responsibleAdultAccept.cpf",
                        "responsibleAdultAccept.telephone",
                        "responsibleAdultAccept.birthdate",
                        "responsibleAdultAccept.addressRequest.street"
                ), invalidFields);

                verifyNoInteractions(responsibleAdultService);
            }
        }

        @Nested
        @DisplayName("cenários de erro vindos do service")
        class failureServiceCases {

            @Test
            @DisplayName("deve propagar a exception quando o responsible adult já existir no sistema")
            void shouldPropagateDuplicateResourceExceptionFromService() throws JsonProcessingException {
                DuplicateResourceException exception = new DuplicateResourceException("O Cpf informado já está em uso no sistema");

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);
                when(responsibleAdultService.createForExistingAccount(userAccount, invitation.getCustomerId(), responsibleAdultProfileDTO))
                        .thenThrow(exception);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> creator.create(invitation, userAccount));

                assertSame(exception, ex);

                verify(responsibleAdultService, times(1)).createForExistingAccount(userAccount, invitation.getCustomerId(), responsibleAdultProfileDTO);
            }

            @Test
            @DisplayName("deve propagar a exception quando o responsible adult for menor de idade")
            void shouldPropagateUnderageExceptionFromService() throws JsonProcessingException {
                UnderageResponsibleAdultException exception = new UnderageResponsibleAdultException("O responsável deve ter 18 anos ou mais");

                when(objectMapper.readValue(invitation.getProfileData(), ResponsibleAdultInvitationDTO.class)).thenReturn(responsibleAdultInvitationDTO);
                when(responsibleAdultService.createForExistingAccount(userAccount, invitation.getCustomerId(), responsibleAdultProfileDTO))
                        .thenThrow(exception);

                strategy.acceptResponsibleAdultInvitation(invitation.getId(), responsibleAdultAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.RESPONSIBLE_ADULT), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                UnderageResponsibleAdultException ex = assertThrows(UnderageResponsibleAdultException.class, () -> creator.create(invitation, userAccount));

                assertSame(exception, ex);

                verify(responsibleAdultService, times(1)).createForExistingAccount(userAccount, invitation.getCustomerId(), responsibleAdultProfileDTO);
            }
        }
    }
}

package com.travel_system.backend_app.service.strategies.invitation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.exceptions.UserNotInvitableException;
import com.travel_system.backend_app.interfaces.ProfileCreator;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Administrator;
import com.travel_system.backend_app.model.Invitation;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.InvitationAcceptResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorInvitationRequestDTO;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorProfileDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.response.InvitationResponseDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InvitationStatus;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.service.AdministratorService;
import com.travel_system.backend_app.service.InvitationService;
import jakarta.inject.Inject;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import kotlin.DslMarker;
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
import org.testcontainers.shaded.org.checkerframework.checker.units.qual.A;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdministratorInvitationProfileStrategyTest {

    @BeforeEach
    void setUp() {
        invitation = new Invitation(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "maria.oliveira@example.com",
                TargetUserType.ADMINISTRATOR,
                InvitationStatus.PENDING,
                "{\"jobTitle\":\"Coordenadora\"}",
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

        administrator = new Administrator(
                UUID.randomUUID(),
                userAccount,
                "Maria",
                "Oliveira",
                "+5575991234567",
                new Address(
                        UUID.randomUUID(),
                        "Rua das Acácias",
                        250,
                        "Centro",
                        "Feira de Santana",
                        "44001000",
                        "Casa 02"
                ),
                null,
                "52998224725",
                LocalDate.of(1995, 4, 12),
                "Coordenadora",
                GeneralStatus.ACTIVE,
                LocalDateTime.now(),
                LocalDateTime.now(),
                null
        );
        administrator.assignCustomer(invitation.getCustomerId());

        administratorInvitationRequestDTO = new AdministratorInvitationRequestDTO(
                "maria.oliveira@example.com",
                new AdministratorInvitationDTO("Coordenadora")
        );

        administratorAcceptDTO = new AdministratorAcceptDTO(
                "Maria",
                "Oliveira",
                "52998224725",
                LocalDate.of(1995, 4, 12),
                "75991234567",
                new AddressRequestDTO(
                        "Rua das Acácias",
                        250,
                        "Centro",
                        "Feira de Santana",
                        "44001000",
                        "Casa 02"
                )
        );

        invitationResponseDTO = new InvitationResponseDTO(
                invitation.getId(),
                invitation.getInvitedUserAccountId(),
                invitation.getInvitedIdentifier(),
                invitation.getTargetUserType(),
                invitation.getInvitationStatus(),
                invitation.getInvitedBy(),
                "Carlos Souza",
                invitation.getExpiresAt(),
                invitation.getCreatedAt(),
                invitation.getRespondedAt()
        );

        invitationAcceptResponseDTO = new InvitationAcceptResponseDTO(
                "access-token",
                "refresh-token",
                UserAccountType.ADMINISTRATOR,
                UUID.randomUUID(),
                invitation.getCustomerId(),
                invitation.getInvitedBy(),
                "Prefeitura de Feira de Santana",
                GeneralStatus.ACTIVE
        );

        administratorInvitationDTO = new AdministratorInvitationDTO(administrator.getJobTitle());

        administratorProfileDTO = new AdministratorProfileDTO(administratorInvitationDTO, administratorAcceptDTO);
    }

    @InjectMocks
    private AdministratorInvitationProfileStrategy admInvProfStrategy;

    @Mock
    private AdministratorService administratorService;
    @Mock
    private InvitationService invitationService;

    @Mock
    private ObjectMapper objectMapper;

    @Spy
    private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();;

    private Invitation invitation;
    private UserAccount userAccount;
    private Administrator administrator;

    private InvitationResponseDTO invitationResponseDTO;
    private InvitationAcceptResponseDTO invitationAcceptResponseDTO;

    private AdministratorInvitationRequestDTO administratorInvitationRequestDTO;
    private AdministratorAcceptDTO administratorAcceptDTO;
    private AdministratorInvitationDTO administratorInvitationDTO;
    private AdministratorProfileDTO administratorProfileDTO;


    @Nested
    class sendAdministratorInvitation {

        @Test
        @DisplayName("deve delegar para o service de iinvite com o email e os dados de invite corretos")
        void shouldDelegateToInvitationServiceWithEmailAndInvitationData() {
            when(invitationService.sendInvitation(administratorInvitationRequestDTO.email(), administratorInvitationRequestDTO.admInvitation()))
                    .thenReturn(invitationResponseDTO);

            InvitationResponseDTO result = admInvProfStrategy.sendAdministratorInvitation(administratorInvitationRequestDTO);

            assertEquals(invitation.getId(), result.id());

            verify(invitationService, times(1)).sendInvitation(administratorInvitationRequestDTO.email(), administratorInvitationRequestDTO.admInvitation());
        }

        @Test
        @DisplayName("deve propagar a exception que veio do service de invitation")
        void shouldPropagateExceptionFromInvitationService() {
            UserNotInvitableException exception = new UserNotInvitableException("Não é possível convidar esse usuário");

            when(invitationService.sendInvitation(administratorInvitationRequestDTO.email(), administratorInvitationRequestDTO.admInvitation()))
                    .thenThrow(exception);

            UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> admInvProfStrategy.sendAdministratorInvitation(administratorInvitationRequestDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).sendInvitation(administratorInvitationRequestDTO.email(), administratorInvitationRequestDTO.admInvitation());
        }
    }
    
    @Nested
    class acceptAdministratorInvitation {

        @Test
        @DisplayName("deve delegar para o service de invitation com o ID e o tipo correto")
        void shouldDelegateWithInvitationIdAndAdministratorType() {
            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), any(ProfileCreator.class)))
                    .thenReturn(invitationAcceptResponseDTO);

            InvitationAcceptResponseDTO result = admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

            assertEquals(invitationAcceptResponseDTO, result);

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), any(ProfileCreator.class));
        }

        @Test
        @DisplayName("deve propagar a exception que vem do service de invites")
        void shouldPropagateExceptionFromInvitationService() {
            UserNotInvitableException exception = new UserNotInvitableException("Não é possível convidar esse usuário");

            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), any(ProfileCreator.class)))
                    .thenThrow(exception);

            UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), any(ProfileCreator.class));
        }
    }
    
    @Nested
    class ProfileCreatorTests {

        @Nested
        class successCases {
            @Test
            @DisplayName("deve criar o administrator com os dados do invite e do accept")
            void shouldCreateAdministratorFromInvitationAndAcceptData() throws JsonProcessingException {
                when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), any(ProfileCreator.class)))
                        .thenReturn(invitationAcceptResponseDTO);
                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(administratorInvitationDTO);
                when(administratorService.createForExistingAccount(userAccount, invitation.getCustomerId(), administratorProfileDTO))
                        .thenReturn(administrator);

                InvitationAcceptResponseDTO result = admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                assertEquals(invitationAcceptResponseDTO, result);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                UUID profileId = profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                assertEquals(administrator.getId(), profileId);

                ArgumentCaptor<AdministratorProfileDTO> admProfileDTOArgCaptor = ArgumentCaptor.forClass(AdministratorProfileDTO.class);

                verify(administratorService, times(1)).createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), admProfileDTOArgCaptor.capture());
                AdministratorProfileDTO capturedValue = admProfileDTOArgCaptor.getValue();

                assertEquals(administratorInvitationDTO, capturedValue.administratorInvitation());
                assertEquals(administratorAcceptDTO, capturedValue.administratorAccept());
            }

            @Test
            @DisplayName("deve usar o customerId do convite ao criar o administrator")
            void shouldUseCustomerIdFromInvitation() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(administratorInvitationDTO);
                when(administratorService.createForExistingAccount(eq(userAccount), any(UUID.class), eq(administratorProfileDTO)))
                        .thenReturn(administrator);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UUID> customerIdArgCaptor = ArgumentCaptor.forClass(UUID.class);
                verify(administratorService, times(1)).createForExistingAccount(eq(userAccount), customerIdArgCaptor.capture(), eq(administratorProfileDTO));

                assertEquals(invitation.getCustomerId(), customerIdArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve repassar para o service a mesma conta autenticada recebida no accept")
            void shouldPassAuthenticatedUserAccountToService() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(administratorInvitationDTO);
                when(administratorService.createForExistingAccount(any(UserAccount.class), eq(invitation.getCustomerId()), eq(administratorProfileDTO)))
                        .thenReturn(administrator);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UserAccount> userAccountArgCaptor = ArgumentCaptor.forClass(UserAccount.class);
                verify(administratorService, times(1)).createForExistingAccount(userAccountArgCaptor.capture(), eq(invitation.getCustomerId()), eq(administratorProfileDTO));

                assertSame(userAccount, userAccountArgCaptor.getValue());
            }

            @Test
            void shouldReturnCreatedAdministratorId() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(administratorInvitationDTO);
                when(administratorService.createForExistingAccount(any(UserAccount.class), eq(invitation.getCustomerId()), eq(administratorProfileDTO)))
                        .thenReturn(administrator);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                UUID profileId = profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UserAccount> userAccountArgCaptor = ArgumentCaptor.forClass(UserAccount.class);
                verify(administratorService, times(1)).createForExistingAccount(userAccountArgCaptor.capture(), eq(invitation.getCustomerId()), eq(administratorProfileDTO));

                assertEquals(administrator.getId(), profileId);
            }
        }

        @Nested
        @DisplayName("cenários de erro dos dados de convite")
        class failureInvitationDataCases {

            @Test
            @DisplayName("deve lançar exception quando o profileData for um JSON inválido")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsInvalidJson() throws JsonProcessingException {
                String invalidProfileData = "{\"jobTitle\":\"Coordenadora\"";
                invitation.setProfileData(invalidProfileData);

                when(objectMapper.readValue(invalidProfileData, AdministratorInvitationDTO.class))
                        .thenThrow(JsonProcessingException.class);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(JsonProcessingException.class, ex.getCause());

                verifyNoInteractions(administratorService);
            }

            @Test
            @DisplayName("deve lançar exception quando o profileData for null")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsNull() throws JsonProcessingException {
                invitation.setProfileData(null);

                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class))
                        .thenThrow(JsonProcessingException.class);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(JsonProcessingException.class, ex.getCause());

                verifyNoInteractions(administratorService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do convite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenInvitationDataIsInvalid() throws JsonProcessingException {
                AdministratorInvitationDTO invalidInvitationDTO = new AdministratorInvitationDTO("abc");

                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                assertEquals(1, ex.getConstraintViolations().size());

                ConstraintViolation<?> violation = ex.getConstraintViolations().iterator().next();
                assertEquals("administratorInvitation.jobTitle", violation.getPropertyPath().toString());
                assertEquals("O seu cargo de responsável deve ter entre 4 e 20 caracteres", violation.getMessage());

                verifyNoInteractions(administratorService);
            }

        }

        @Nested
        @DisplayName("cenários de erro dos dados de aceite")
        class failureAcceptInvitationDataCases {

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do aceite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenAcceptDataIsInvalid() throws JsonProcessingException {
                AdministratorAcceptDTO invalidAcceptDTO = new AdministratorAcceptDTO(
                        "adm",
                        "lastname",
                        "09864567892",
                        LocalDate.of(1987, 5, 3),
                        "765908946456",
                        null
                );

                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(administratorInvitationDTO);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("administratorAccept.name", "administratorAccept.telephone"), invalidFields);

                verifyNoInteractions(administratorService);
            }

            @Test
            @DisplayName("deve reportar de uma só vez todas as violações do convite e do aceite")
            void shouldReportAllViolationsAtOnce() throws JsonProcessingException {
                AdministratorInvitationDTO invalidInvitationDTO = new AdministratorInvitationDTO("abc");
                AdministratorAcceptDTO invalidAcceptDTO = new AdministratorAcceptDTO(
                        "adm",
                        "sobrenome longo",
                        "123",
                        LocalDate.now().plusDays(1),
                        "7599",
                        new AddressRequestDTO(
                                "Rua",
                                250,
                                "Centro",
                                "Feira de Santana",
                                "44001000",
                                "Casa 02"
                        )
                );

                when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(7, ex.getConstraintViolations().size());
                assertEquals(Set.of(
                        "administratorInvitation.jobTitle",
                        "administratorAccept.name",
                        "administratorAccept.lastName",
                        "administratorAccept.cpf",
                        "administratorAccept.birthdate",
                        "administratorAccept.telephone",
                        "administratorAccept.addressRequest.street"
                ), invalidFields);

                verifyNoInteractions(administratorService);
            }
        }

        @Test
        @DisplayName("deve propagar a exception que vem do service de administrator")
        void shouldPropagateExceptionFromAdministratorService() throws JsonProcessingException {
            DuplicateResourceException exception = new DuplicateResourceException("Já existe um usuário com esse cpf no sistema");

            when(objectMapper.readValue(invitation.getProfileData(), AdministratorInvitationDTO.class)).thenReturn(administratorInvitationDTO);
            when(administratorService.createForExistingAccount(userAccount, invitation.getCustomerId(), administratorProfileDTO))
                    .thenThrow(exception);

            admInvProfStrategy.acceptAdministratorInvitation(invitation.getId(), administratorAcceptDTO);

            ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.ADMINISTRATOR), profileCreatorArgCaptor.capture());

            ProfileCreator creator = profileCreatorArgCaptor.getValue();

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> creator.create(invitation, userAccount));

            assertSame(exception, ex);

            verify(administratorService, times(1)).createForExistingAccount(userAccount, invitation.getCustomerId(), administratorProfileDTO);
        }
    }
}
package com.travel_system.backend_app.service.strategies.invitation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.exceptions.InvitationExpiredException;
import com.travel_system.backend_app.exceptions.UserNotInvitableException;
import com.travel_system.backend_app.interfaces.ProfileCreator;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Cnh;
import com.travel_system.backend_app.model.Driver;
import com.travel_system.backend_app.model.Invitation;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.InvitationAcceptResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverInvitationRequestDTO;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverProfileDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.request.CnhRequestDTO;
import com.travel_system.backend_app.model.dtos.response.InvitationResponseDTO;
import com.travel_system.backend_app.model.enums.CnhCategory;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InvitationStatus;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.service.DriverService;
import com.travel_system.backend_app.service.InvitationService;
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
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverInvitationProfileStrategyTest {

    @BeforeEach
    void setUp() {
        invitation = new Invitation(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "carlos.souza@example.com",
                TargetUserType.DRIVER,
                InvitationStatus.PENDING,
                "{\"driverShifts\":[\"MORNING\",\"AFTERNOON\"],\"areaOfActivity\":\"Feira de Santana\"}",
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

        cnh = new Cnh(
                UUID.randomUUID(),
                "04512378960",
                new HashSet<>(Set.of(CnhCategory.CATEGORY_B, CnhCategory.CATEGORY_D)),
                null,
                LocalDate.now().plusYears(3),
                LocalDate.of(2010, 5, 14),
                Instant.now(),
                Instant.now()
        );
        cnh.assignCustomer(invitation.getCustomerId());

        driver = new Driver(
                UUID.randomUUID(),
                userAccount,
                "Carlos",
                "Souza",
                "+5575998877665",
                "52998224725",
                new Address(
                        UUID.randomUUID(),
                        "Rua das Acácias",
                        250,
                        "Centro",
                        "Feira de Santana",
                        "44001000",
                        "Casa 02"
                ),
                cnh,
                null,
                LocalDate.of(1985, 7, 22),
                GeneralStatus.ACTIVE,
                "Feira de Santana",
                0,
                LocalDateTime.now(),
                LocalDateTime.now(),
                null
        );
        driver.setDriverShifts(new HashSet<>(Set.of(Shift.MORNING, Shift.AFTERNOON)));
        driver.assignCustomer(invitation.getCustomerId());

        cnh.setDriver(driver);

        driverInvitationDTO = new DriverInvitationDTO(
                Set.of(Shift.MORNING, Shift.AFTERNOON),
                "Feira de Santana"
        );

        driverInvitationRequestDTO = new DriverInvitationRequestDTO(
                "carlos.souza@example.com",
                driverInvitationDTO
        );

        addressRequestDTO = new AddressRequestDTO(
                "Rua das Acácias",
                250,
                "Centro",
                "Feira de Santana",
                "44001000",
                "Casa 02"
        );

        cnhRequestDTO = new CnhRequestDTO(
                "04512378960",
                Set.of(CnhCategory.CATEGORY_B, CnhCategory.CATEGORY_D),
                LocalDate.now().plusYears(3),
                LocalDate.of(2010, 5, 14)
        );

        driverAcceptDTO = new DriverAcceptDTO(
                "Carlos",
                "Souza",
                "52998224725",
                "75998877665",
                LocalDate.of(1985, 7, 22),
                addressRequestDTO,
                cnhRequestDTO
        );

        driverProfileDTO = new DriverProfileDTO(driverAcceptDTO, driverInvitationDTO);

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
                UserAccountType.DRIVER,
                driver.getId(),
                invitation.getCustomerId(),
                invitation.getInvitedBy(),
                "Prefeitura de Feira de Santana",
                GeneralStatus.ACTIVE
        );
    }

    @InjectMocks
    private DriverInvitationProfileStrategy strategy;

    @Mock
    private DriverService driverService;
    @Mock
    private InvitationService invitationService;

    @Mock
    private ObjectMapper objectMapper;

    @Spy
    private Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private Invitation invitation;
    private UserAccount userAccount;
    private Driver driver;
    private Cnh cnh;

    private InvitationResponseDTO invitationResponseDTO;
    private InvitationAcceptResponseDTO invitationAcceptResponseDTO;

    private DriverInvitationRequestDTO driverInvitationRequestDTO;
    private DriverInvitationDTO driverInvitationDTO;
    private DriverAcceptDTO driverAcceptDTO;
    private DriverProfileDTO driverProfileDTO;
    private AddressRequestDTO addressRequestDTO;
    private CnhRequestDTO cnhRequestDTO;

    @Nested 
    class sendDriverInvitation {

        @Test
        @DisplayName("deve delegar ao invitation service com o email e os dados de invite")
        void shouldDelegateToInvitationServiceWithEmailAndInvitationData() {
            when(invitationService.sendInvitation(driverInvitationRequestDTO.email(), driverInvitationRequestDTO.driverInvitation()))
                    .thenReturn(invitationResponseDTO);

            InvitationResponseDTO result = strategy.sendDriverInvitation(driverInvitationRequestDTO);

            assertNotNull(result);

            verify(invitationService, times(1)).sendInvitation(driverInvitationRequestDTO.email(), driverInvitationRequestDTO.driverInvitation());

        }

        @Test
        void shouldPropagateExceptionFromInvitationService() {
            UserNotInvitableException exception = new UserNotInvitableException("Não foi possível convidar esse usuário");

            when(invitationService.sendInvitation(driverInvitationRequestDTO.email(), driverInvitationRequestDTO.driverInvitation()))
                    .thenThrow(exception);

            UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> strategy.sendDriverInvitation(driverInvitationRequestDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).sendInvitation(driverInvitationRequestDTO.email(), driverInvitationRequestDTO.driverInvitation());
        }
    }

    @Nested
    class acceptDriverInvitation {

        @Test
        void shouldDelegateWithInvitationIdAndDriverType() {
            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), any(ProfileCreator.class))).thenReturn(invitationAcceptResponseDTO);

            InvitationAcceptResponseDTO result = strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);
            
            assertNotNull(result);
            
            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), any(ProfileCreator.class));
        }

        @Test
        @DisplayName("deve propagar a exception que vem do service de invites")
        void shouldPropagateExceptionFromInvitationService() {
            InvitationExpiredException exception = new InvitationExpiredException("O convite expirou");

            when(invitationService.acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), any(ProfileCreator.class)))
                    .thenThrow(exception);

            InvitationExpiredException ex = assertThrows(InvitationExpiredException.class, () -> strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO));

            assertEquals(exception.getMessage(), ex.getMessage());

            verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), any(ProfileCreator.class));
            verifyNoInteractions(driverService);
        }
    }

    @Nested
    class ProfileCreatorTests {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve criar o driver com os dados do invite e do accept")
            void shouldCreateDriverFromInvitationAndAcceptData() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);
                when(driverService.createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), any(DriverProfileDTO.class)))
                        .thenReturn(driver);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<DriverProfileDTO> driverProfileDTOArgCaptor = ArgumentCaptor.forClass(DriverProfileDTO.class);
                verify(driverService, times(1)).createForExistingAccount(eq(userAccount), eq(invitation.getCustomerId()), driverProfileDTOArgCaptor.capture());

                DriverProfileDTO capturedValue = driverProfileDTOArgCaptor.getValue();

                assertEquals(driverInvitationDTO, capturedValue.driverInvitation());
                assertEquals(driverAcceptDTO, capturedValue.driverAccept());
            }

            @Test
            @DisplayName("deve usar o customerId do convite ao criar o driver")
            void shouldUseCustomerIdFromInvitation() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);
                when(driverService.createForExistingAccount(eq(userAccount), any(UUID.class), eq(driverProfileDTO)))
                        .thenReturn(driver);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UUID> customerIdArgCaptor = ArgumentCaptor.forClass(UUID.class);
                verify(driverService, times(1)).createForExistingAccount(eq(userAccount), customerIdArgCaptor.capture(), eq(driverProfileDTO));

                assertEquals(invitation.getCustomerId(), customerIdArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve repassar para o service a mesma conta autenticada recebida no accept")
            void shouldPassAuthenticatedUserAccountToService() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);
                when(driverService.createForExistingAccount(any(UserAccount.class), eq(invitation.getCustomerId()), eq(driverProfileDTO)))
                        .thenReturn(driver);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                ArgumentCaptor<UserAccount> userAccountArgCaptor = ArgumentCaptor.forClass(UserAccount.class);
                verify(driverService, times(1)).createForExistingAccount(userAccountArgCaptor.capture(), eq(invitation.getCustomerId()), eq(driverProfileDTO));

                assertSame(userAccount, userAccountArgCaptor.getValue());
            }

            @Test
            @DisplayName("deve retornar o ID do driver criado")
            void shouldReturnCreatedDriverId() throws JsonProcessingException {
                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);
                when(driverService.createForExistingAccount(userAccount, invitation.getCustomerId(), driverProfileDTO))
                        .thenReturn(driver);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                UUID profileId = profileCreatorArgCaptor.getValue().create(invitation, userAccount);

                assertEquals(driver.getId(), profileId);
            }
        }

        @Nested
        class failureInviteCases {

            @Test
            @DisplayName("deve lançar exception quando o profileData for um JSON inválido")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsInvalidJson() throws JsonProcessingException {
                String invalidProfileData = "{\"driverShifts\":[\"MORNING\"],\"areaOfActivity\":\"Feira de Santana\"";
                invitation.setProfileData(invalidProfileData);

                when(objectMapper.readValue(invalidProfileData, DriverInvitationDTO.class))
                        .thenThrow(JsonProcessingException.class);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(JsonProcessingException.class, ex.getCause());

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar exception quando o profileData for null")
            void shouldThrowIllegalStateExceptionWhenProfileDataIsNull() throws JsonProcessingException {
                invitation.setProfileData(null);

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class))
                        .thenThrow(IllegalArgumentException.class);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> creator.create(invitation, userAccount));

                assertEquals("profileData inválido no convite", ex.getMessage());
                assertInstanceOf(IllegalArgumentException.class, ex.getCause());

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do convite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenInvitationDataIsInvalid() throws JsonProcessingException {
                DriverInvitationDTO invalidInvitationDTO = new DriverInvitationDTO(Set.of(), " ");

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), driverAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverInvitation.driverShifts", "driverInvitation.areaOfActivity"), invalidFields);

                verifyNoInteractions(driverService);
            }
        }

        @Nested
        class failureAcceptCases {

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando os dados do aceite forem inválidos")
            void shouldThrowConstraintViolationExceptionWhenAcceptDataIsInvalid() throws JsonProcessingException {
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
                        "adm",
                        driverAcceptDTO.lastName(),
                        driverAcceptDTO.cpf(),
                        "7599",
                        driverAcceptDTO.birthdate(),
                        addressRequestDTO,
                        cnhRequestDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverAccept.name", "driverAccept.telephone"), invalidFields);

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a CNH não for informada")
            void shouldThrowConstraintViolationExceptionWhenCnhIsMissing() throws JsonProcessingException {
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
                        driverAcceptDTO.name(),
                        driverAcceptDTO.lastName(),
                        driverAcceptDTO.cpf(),
                        driverAcceptDTO.telephone(),
                        driverAcceptDTO.birthdate(),
                        addressRequestDTO,
                        null
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverAccept.cnhRequest"), invalidFields);

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando o número da CNH não tiver 11 dígitos")
            void shouldThrowConstraintViolationExceptionWhenCnhNumberHasWrongLength() throws JsonProcessingException {
                CnhRequestDTO invalidCnhDTO = new CnhRequestDTO(
                        "0451237896",
                        cnhRequestDTO.cnhCategories(),
                        cnhRequestDTO.cnhExpirationDate(),
                        cnhRequestDTO.cnhFirstIssueDate()
                );
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
                        driverAcceptDTO.name(),
                        driverAcceptDTO.lastName(),
                        driverAcceptDTO.cpf(),
                        driverAcceptDTO.telephone(),
                        driverAcceptDTO.birthdate(),
                        addressRequestDTO,
                        invalidCnhDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverAccept.cnhRequest.cnhNumber"), invalidFields);

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a CNH não tiver categorias")
            void shouldThrowConstraintViolationExceptionWhenCnhCategoriesAreEmpty() throws JsonProcessingException {
                CnhRequestDTO invalidCnhDTO = new CnhRequestDTO(
                        cnhRequestDTO.cnhNumber(),
                        Set.of(),
                        cnhRequestDTO.cnhExpirationDate(),
                        cnhRequestDTO.cnhFirstIssueDate()
                );
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
                        driverAcceptDTO.name(),
                        driverAcceptDTO.lastName(),
                        driverAcceptDTO.cpf(),
                        driverAcceptDTO.telephone(),
                        driverAcceptDTO.birthdate(),
                        addressRequestDTO,
                        invalidCnhDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverAccept.cnhRequest.cnhCategories"), invalidFields);

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a data de expiração da CNH não estiver no futuro")
            void shouldThrowConstraintViolationExceptionWhenCnhExpirationDateIsNotInFuture() throws JsonProcessingException {
                CnhRequestDTO invalidCnhDTO = new CnhRequestDTO(
                        cnhRequestDTO.cnhNumber(),
                        cnhRequestDTO.cnhCategories(),
                        LocalDate.now(),
                        cnhRequestDTO.cnhFirstIssueDate()
                );
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
                        driverAcceptDTO.name(),
                        driverAcceptDTO.lastName(),
                        driverAcceptDTO.cpf(),
                        driverAcceptDTO.telephone(),
                        driverAcceptDTO.birthdate(),
                        addressRequestDTO,
                        invalidCnhDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverAccept.cnhRequest.cnhExpirationDate"), invalidFields);

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve lançar ConstraintViolationException quando a data da primeira emissão da CNH não estiver no passado")
            void shouldThrowConstraintViolationExceptionWhenCnhFirstIssueDateIsNotInPast() throws JsonProcessingException {
                CnhRequestDTO invalidCnhDTO = new CnhRequestDTO(
                        cnhRequestDTO.cnhNumber(),
                        cnhRequestDTO.cnhCategories(),
                        cnhRequestDTO.cnhExpirationDate(),
                        LocalDate.now()
                );
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
                        driverAcceptDTO.name(),
                        driverAcceptDTO.lastName(),
                        driverAcceptDTO.cpf(),
                        driverAcceptDTO.telephone(),
                        driverAcceptDTO.birthdate(),
                        addressRequestDTO,
                        invalidCnhDTO
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(driverInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(Set.of("driverAccept.cnhRequest.cnhFirstIssueDate"), invalidFields);

                verifyNoInteractions(driverService);
            }

            @Test
            @DisplayName("deve reportar de uma só vez todas as violações do convite e do aceite")
            void shouldReportAllViolationsAtOnce() throws JsonProcessingException {
                DriverInvitationDTO invalidInvitationDTO = new DriverInvitationDTO(Set.of(), " ");
                DriverAcceptDTO invalidAcceptDTO = new DriverAcceptDTO(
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
                        new CnhRequestDTO(
                                "123",
                                Set.of(),
                                LocalDate.now(),
                                LocalDate.now()
                        )
                );

                when(objectMapper.readValue(invitation.getProfileData(), DriverInvitationDTO.class)).thenReturn(invalidInvitationDTO);

                strategy.acceptDriverInvitation(invitation.getId(), invalidAcceptDTO);

                ArgumentCaptor<ProfileCreator> profileCreatorArgCaptor = ArgumentCaptor.forClass(ProfileCreator.class);
                verify(invitationService, times(1)).acceptInvitation(eq(invitation.getId()), eq(TargetUserType.DRIVER), profileCreatorArgCaptor.capture());

                ProfileCreator creator = profileCreatorArgCaptor.getValue();

                ConstraintViolationException ex = assertThrows(ConstraintViolationException.class, () -> creator.create(invitation, userAccount));

                Set<String> invalidFields = ex.getConstraintViolations().stream()
                        .map(violation -> violation.getPropertyPath().toString())
                        .collect(Collectors.toSet());

                assertEquals(12, ex.getConstraintViolations().size());
                assertEquals(Set.of(
                        "driverInvitation.driverShifts",
                        "driverInvitation.areaOfActivity",
                        "driverAccept.name",
                        "driverAccept.lastName",
                        "driverAccept.cpf",
                        "driverAccept.telephone",
                        "driverAccept.birthdate",
                        "driverAccept.addressRequest.street",
                        "driverAccept.cnhRequest.cnhNumber",
                        "driverAccept.cnhRequest.cnhCategories",
                        "driverAccept.cnhRequest.cnhExpirationDate",
                        "driverAccept.cnhRequest.cnhFirstIssueDate"
                ), invalidFields);

                verifyNoInteractions(driverService);
            }
        }
    }
}

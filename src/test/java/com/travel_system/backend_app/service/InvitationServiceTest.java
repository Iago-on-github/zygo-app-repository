package com.travel_system.backend_app.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.events.invitations.InvitationAcceptedEvent;
import com.travel_system.backend_app.events.invitations.InvitationCreatedEvent;
import com.travel_system.backend_app.events.invitations.InvitationDeclinedEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.guards.CustomerAccessGuard;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.InvitationProfileData;
import com.travel_system.backend_app.interfaces.ProfileCreator;
import com.travel_system.backend_app.interfaces.mappers.response.InvitationResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.invitation.InvitationAcceptResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.MyInvitationResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.InstitutionCatalogResponseDTO;
import com.travel_system.backend_app.model.dtos.invitation.student.StudentInvitationDTO;
import com.travel_system.backend_app.model.dtos.response.InvitationResponseDTO;
import com.travel_system.backend_app.model.enums.BusinessErrorCode;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.ClientSector;
import com.travel_system.backend_app.model.enums.CitySize;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InstitutionType;
import com.travel_system.backend_app.model.enums.InvitationStatus;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.AdministratorRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.InvitationRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.travel_system.backend_app.config.constants.GlobalAppConstants.INVITE_EXPIRES_AT;
import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvitationServiceTest {

    @BeforeEach
    void setUp() {
        UUID customerId = UUID.randomUUID();

        // tenant
        TenantContext.setCurrentTenant(customerId);

        // auth
        Authentication auth = new UsernamePasswordAuthenticationToken(adminEmail, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        userAccount = new UserAccount(
                UUID.randomUUID(),
                adminEmail,
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.ADMINISTRATOR,
                true,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS),
                LocalDate.now().minusDays(30),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS)
        );

        Address address = new Address(
                UUID.randomUUID(),
                "Rua das Flores",
                123,
                "Centro",
                "Feira de Santana",
                "44001-000",
                "Apto 101"
        );

        administrator = new Administrator(
                UUID.randomUUID(),
                userAccount,
                "Admin",
                "Exemplo",
                "+5575903827183",
                address,
                null,
                "123.456.789-09",
                LocalDate.of(2003, 9, 3),
                "Secretário Geral",
                GeneralStatus.ACTIVE,
                LocalDateTime.now().minusDays(20),
                LocalDateTime.now().minusDays(1),
                null
        );
        administrator.assignCustomer(customerId);

        invitation = new Invitation(
                UUID.randomUUID(),
                administrator.getUserAccount().getId(),
                "convidado@gmail.com",
                TargetUserType.STUDENT,
                InvitationStatus.PENDING,
                "{\"targetUserType\":\"STUDENT\"}",
                "fake-verification-token-hash",
                administrator.getUserAccount().getId(),
                Instant.now().plus(7, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                0L
        );
        invitation.assignCustomer(customerId);

        invitationResponseDTO = new InvitationResponseDTO(
                invitation.getId(),
                invitation.getInvitedUserAccountId(),
                invitation.getInvitedIdentifier(),
                invitation.getTargetUserType(),
                invitation.getInvitationStatus(),
                invitation.getInvitedBy(),
                administrator.getName(),
                invitation.getExpiresAt(),
                invitation.getCreatedAt(),
                invitation.getRespondedAt()
        );

        City city = new City(
                LocalDate.now().minusDays(1),
                LocalDate.now().minusDays(60),
                GeneralStatus.ACTIVE,
                CitySize.CITY,
                "Feira de Santana",
                UUID.randomUUID()
        );

        Address customerAddress = new Address(
                UUID.randomUUID(),
                "Avenida Principal",
                456,
                "Centro",
                "Feira de Santana",
                "44002-000",
                null
        );

        customer = new Customer(
                customerId,
                "Customer Exemplo",
                "customer-exemplo",
                "Customer Exemplo LTDA",
                "12345678000190",
                "contato@customer.com",
                "+5575900000000",
                GeneralStatus.ACTIVE,
                city,
                ClientSector.PUBLIC_CLIENT,
                null,
                customerAddress,
                null,
                null,
                false,
                true,
                LocalDate.now().minusDays(30),
                30,
                30,
                7,
                CustomerPlan.LITE,
                Set.of(Shift.MORNING, Shift.NIGHT),
                Set.of(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
                "America/Sao_Paulo",
                true,
                Instant.now().minus(60, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS)
        );
    }

    @AfterEach
    void tearDown() {
        TenantContext.removeCurrentTenant();
        SecurityContextHolder.clearContext();
    }

    @InjectMocks
    private InvitationService invitationService;

    @Mock
    private InvitationRepository invitationRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private AdministratorRepository administratorRepository;
    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private InstitutionService institutionService;
    @Mock
    private PermissionsService permissionsService;
    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private InvitationResponseMapper invitationResponseMapper;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private ProfileCreator creator;

    @Mock
    private CustomerAccessGuard customerAccessGuard;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private Administrator administrator;
    private UserAccount userAccount;
    private Invitation invitation;
    private Customer customer;

    private InvitationResponseDTO invitationResponseDTO;

    private String adminEmail = "admin@gmail.com";

    private ArgumentCaptor<Invitation> invArgCaptor = ArgumentCaptor.forClass(Invitation.class);

    @Nested
    class listCustomerInvitations {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve retornar o mapeamento de invitações com os nomes de quem realizou o convite")
            void shouldReturnMappedInvitationsWithInviterNames() {
                Pageable pageRequest = PageRequest.of(0, 15);
                PageImpl<Invitation> invPageMock = new PageImpl<>(List.of(invitation), pageRequest, 20);

                InvitationStatus invitationStatus = InvitationStatus.PENDING;

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findInvitationsByCustomerIdAndStatusOptional(getCurrentTenant(), invitationStatus, pageRequest)).thenReturn(invPageMock);
                when(administratorRepository.findAllByUserAccountIdIn(any())).thenReturn(List.of(administrator));
                when(invitationResponseMapper.toResponse(eq(invitation), any(), any())).thenReturn(invitationResponseDTO);

                Page<InvitationResponseDTO> result = invitationService.listCustomerInvitations(invitationStatus, pageRequest);

                assertNotNull(result);

                assertEquals(administrator.getName(), result.getContent().getFirst().invitedByName());
                assertEquals(administrator.getUserAccount().getId(), result.getContent().getFirst().invitedBy());

                verify(administratorRepository, times(1)).findByEmail(adminEmail);
                verify(administratorRepository, times(1)).findAllByUserAccountIdIn(any());

                verify(invitationRepository, times(1)).findInvitationsByCustomerIdAndStatusOptional(getCurrentTenant(), invitationStatus, pageRequest);
                verify(invitationResponseMapper, times(1)).toResponse(eq(invitation), eq(administrator.getName()), any());

            }

            @Test
            @DisplayName("deve consultar os convites pelo customer do administrador, status e paginação informados")
            void shouldQueryByAdministratorCustomerAndStatus() {
                Pageable pageRequest = PageRequest.of(1, 10);
                InvitationStatus invitationStatus = InvitationStatus.ACCEPTED;

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findInvitationsByCustomerIdAndStatusOptional(administrator.getCustomerId(), invitationStatus, pageRequest))
                        .thenReturn(Page.empty(pageRequest));

                Page<InvitationResponseDTO> result = invitationService.listCustomerInvitations(invitationStatus, pageRequest);

                assertTrue(result.isEmpty());
                assertEquals(pageRequest, result.getPageable());

                verify(administratorRepository, times(1)).findByEmail(adminEmail);
                verify(invitationRepository, times(1)).findInvitationsByCustomerIdAndStatusOptional(administrator.getCustomerId(), invitationStatus, pageRequest);
                verifyNoMoreInteractions(invitationRepository, administratorRepository);

                verifyNoInteractions(invitationResponseMapper);
            }

            @Test
            @DisplayName("deve passar o status null quando ele não for informado")
            void shouldPassNullStatusWhenNotProvided() {
                Pageable pageRequest = PageRequest.of(0, 15);
                PageImpl<Invitation> invPageMock = new PageImpl<>(List.of(invitation), pageRequest, 20);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findInvitationsByCustomerIdAndStatusOptional(eq(getCurrentTenant()), isNull(), eq(pageRequest))).thenReturn(invPageMock);
                when(administratorRepository.findAllByUserAccountIdIn(any())).thenReturn(List.of(administrator));
                when(invitationResponseMapper.toResponse(eq(invitation), any(), any())).thenReturn(invitationResponseDTO);

                Page<InvitationResponseDTO> result = invitationService.listCustomerInvitations(null, pageRequest);

                assertNotNull(result);

                assertEquals(administrator.getName(), result.getContent().getFirst().invitedByName());
                assertEquals(administrator.getUserAccount().getId(), result.getContent().getFirst().invitedBy());

                verify(invitationRepository, times(1)).findInvitationsByCustomerIdAndStatusOptional(eq(getCurrentTenant()), isNull(), eq(pageRequest));
            }

            @Test
            @DisplayName("deve buscar quem convidou uma única vez para a página inteira, sem repetir IDs")
            void shouldQueryInvitersOnceForWholePage() {
                Pageable pageRequest = PageRequest.of(0, 15);
                InvitationStatus invitationStatus = InvitationStatus.PENDING;

                UserAccount thirdUserAccount = new UserAccount();
                thirdUserAccount.setId(UUID.randomUUID());

                Administrator thirdAdm = new Administrator();
                thirdAdm.setUserAccount(thirdUserAccount);
                thirdAdm.setName("Terceiro Admin");

                UUID inviterId = administrator.getUserAccount().getId();
                UUID thirdInviterId = thirdUserAccount.getId();

                // dois convites do mesmo administrador e um de outro
                Invitation firstInvitation = new Invitation();
                firstInvitation.setInvitedBy(inviterId);
                Invitation secondInvitation = new Invitation();
                secondInvitation.setInvitedBy(inviterId);
                Invitation thirdInvitation = new Invitation();
                thirdInvitation.setInvitedBy(thirdInviterId);

                PageImpl<Invitation> invPageMock = new PageImpl<>(List.of(firstInvitation, secondInvitation, thirdInvitation), pageRequest, 3);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findInvitationsByCustomerIdAndStatusOptional(getCurrentTenant(), invitationStatus, pageRequest)).thenReturn(invPageMock);
                when(administratorRepository.findAllByUserAccountIdIn(any())).thenReturn(List.of(administrator, thirdAdm));
                when(invitationResponseMapper.toResponse(any(), any(), any())).thenReturn(invitationResponseDTO);

                Page<InvitationResponseDTO> result = invitationService.listCustomerInvitations(invitationStatus, pageRequest);

                assertEquals(3, result.getContent().size());

                verify(administratorRepository, times(1)).findByEmail(adminEmail);
                verify(administratorRepository, times(1)).findAllByUserAccountIdIn(Set.of(inviterId, thirdInviterId));
                verifyNoMoreInteractions(administratorRepository);

                // cada convite recebe o nome de quem o enviou
                verify(invitationResponseMapper, times(1)).toResponse(same(firstInvitation), eq(administrator.getName()), any());
                verify(invitationResponseMapper, times(1)).toResponse(same(secondInvitation), eq(administrator.getName()), any());
                verify(invitationResponseMapper, times(1)).toResponse(same(thirdInvitation), eq(thirdAdm.getName()), any());
            }

            @Test
            @DisplayName("deve mapear o convite com nome null quando quem convidou não for encontrado")
            void shouldMapWithNullInviterNameWhenInviterNotFound() {
                Pageable pageRequest = PageRequest.of(0, 15);
                InvitationStatus invitationStatus = InvitationStatus.PENDING;

                // convite enviado por alguém que não é mais encontrado como administrador
                UUID unknownInviterId = UUID.randomUUID();
                invitation.setInvitedBy(unknownInviterId);

                PageImpl<Invitation> invPageMock = new PageImpl<>(List.of(invitation), pageRequest, 1);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findInvitationsByCustomerIdAndStatusOptional(getCurrentTenant(), invitationStatus, pageRequest)).thenReturn(invPageMock);
                when(administratorRepository.findAllByUserAccountIdIn(Set.of(unknownInviterId))).thenReturn(List.of());
                when(invitationResponseMapper.toResponse(eq(invitation), isNull(), any())).thenReturn(invitationResponseDTO);

                Page<InvitationResponseDTO> result = invitationService.listCustomerInvitations(invitationStatus, pageRequest);

                // o convite continua na listagem, apenas sem o nome de quem convidou
                assertEquals(List.of(invitationResponseDTO), result.getContent());

                verify(administratorRepository, times(1)).findAllByUserAccountIdIn(Set.of(unknownInviterId));
                verify(invitationResponseMapper, times(1)).toResponse(eq(invitation), isNull(), any());
            }

            @Test
            @DisplayName("deve retornar página vazia sem buscar quem convidou quando não houver convites")
            void shouldReturnEmptyPageWithoutQueryingInviters() {
                Pageable pageRequest = PageRequest.of(0, 15);
                InvitationStatus invitationStatus = InvitationStatus.PENDING;

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findInvitationsByCustomerIdAndStatusOptional(getCurrentTenant(), invitationStatus, pageRequest)).thenReturn(Page.empty(pageRequest));

                Page<InvitationResponseDTO> result = invitationService.listCustomerInvitations(invitationStatus, pageRequest);

                assertTrue(result.isEmpty());
                assertEquals(0, result.getTotalElements());
                assertEquals(pageRequest, result.getPageable());

                // sem convites na página, não há quem buscar nem o que mapear
                verify(administratorRepository, never()).findAllByUserAccountIdIn(any());
                verifyNoInteractions(invitationResponseMapper);
            }
        }

        @Test
        @DisplayName("deve lançar exception quando o administrador estiver inativo no sistema")
        void shouldThrowInactiveAccountExceptionWhenAdministratorIsInactive() {
            administrator.setStatus(GeneralStatus.INACTIVE);

            when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));

            Pageable pageRequest = PageRequest.of(0, 15);

            InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> invitationService.listCustomerInvitations(InvitationStatus.PENDING, pageRequest));

            assertEquals("Administrador inativo no sistema", ex.getMessage());

            verifyNoInteractions(invitationResponseMapper, invitationRepository);
        }
    }

    @Nested
    class getInvitationInstitutions {

        @Test
        @DisplayName("deve retornar o catalogo ativo das instituições do customer")
        void shouldReturnActiveCatalogOfInvitationCustomer() {
            List<InstitutionCatalogResponseDTO> catalog = List.of(
                    new InstitutionCatalogResponseDTO(
                            UUID.randomUUID(),
                            "Instituição Exemplo",
                            InstitutionType.UNIVERSITY,
                            List.of(new InstitutionCatalogResponseDTO.CatalogCourseDTO(UUID.randomUUID(), "Curso Exemplo"))
                    )
            );

            when(customerTimeService.instant()).thenReturn(Instant.now());
            when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
            when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));
            when(institutionService.getActiveCatalogByCustomer(invitation.getCustomerId())).thenReturn(catalog);

            List<InstitutionCatalogResponseDTO> result = invitationService.getInvitationInstitutions(invitation.getId());

            assertEquals(catalog, result);

            verify(userAccountRepository, times(1)).findUserByEmail(userAccount.getEmail());
            verify(invitationRepository, times(1)).findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId());

            verify(institutionService, times(1)).getActiveCatalogByCustomer(invitation.getCustomerId());
        }

        @Nested
        class failureCases {

            @Test
            void shouldThrowEntityNotFoundExceptionWhenUserNotFound() {
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(null);

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> invitationService.getInvitationInstitutions(invitation.getId()));
                
                assertEquals("User não encontrado", ex.getMessage());
                
                verifyNoMoreInteractions(userAccountRepository);
                
                verifyNoMoreInteractions(invitationRepository, institutionService);
            }

            @Test
            void shouldThrowInvitationNotFoundExceptionWhenInvitationDoesNotBelongToUser() {
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.empty());

                InvitationNotFoundException ex = assertThrows(InvitationNotFoundException.class, () -> invitationService.getInvitationInstitutions(invitation.getId()));

                assertEquals("Convite não encontrado", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoMoreInteractions(institutionService);
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = {"ACCEPTED", "DECLINED", "REVOKED", "EXPIRED"})
            void shouldThrowInvitationExpiredExceptionWhenInvitationIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationExpiredException ex = assertThrows(InvitationExpiredException.class, () -> invitationService.getInvitationInstitutions(invitation.getId()));

                assertEquals("O convite não está mais disponível", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoMoreInteractions(institutionService);
            }

            @Test
            @DisplayName("deve lançar exception caso o convite esteja como PENDING mas já está expirado")
            void shouldThrowInvitationExpiredExceptionWhenInvitationIsExpired() {
                invitation.setInvitationStatus(InvitationStatus.PENDING);
                invitation.setExpiresAt(Instant.now().minus(2, ChronoUnit.DAYS));

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationExpiredException ex = assertThrows(InvitationExpiredException.class, () -> invitationService.getInvitationInstitutions(invitation.getId()));

                assertEquals("O convite não está mais disponível", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoMoreInteractions(institutionService);
            }
        }
    }

    @Nested
    class revokeInvitation {

        @Test
        void shouldRevokePendingInvitation() {
            Instant now = Instant.now();
            invitation.setInvitationStatus(InvitationStatus.PENDING);

            when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
            when(customerTimeService.instant()).thenReturn(now);
            when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));

            invitationService.revokeInvitation(invitation.getId());

            assertEquals(InvitationStatus.REVOKED, invitation.getInvitationStatus());
            assertEquals(now, invitation.getRespondedAt());

            verify(customerTimeService, times(1)).instant();
            verify(invitationRepository, times(1)).findById(invitation.getId());
        }

        @Test
        void shouldThrowInactiveAccountExceptionWhenAdministratorIsInactive() {
            administrator.setStatus(GeneralStatus.INACTIVE);
            invitation.setInvitationStatus(InvitationStatus.PENDING);

            when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));

            InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> invitationService.revokeInvitation(invitation.getId()));

            assertEquals("Administrador inativo no sistema", ex.getMessage());

            assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());
            assertNull(invitation.getRespondedAt());
            
            verify(administratorRepository, times(1)).findByEmail(adminEmail);
           
            verifyNoInteractions(invitationRepository, customerTimeService);
        }

        @Test
        void shouldThrowInvitationNotFoundExceptionWhenInvitationDoesNotExist() {
            invitation.setInvitationStatus(InvitationStatus.PENDING);

            when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
            when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.empty());

            InvitationNotFoundException ex = assertThrows(InvitationNotFoundException.class, () -> invitationService.revokeInvitation(invitation.getId()));
            
            assertEquals("Invitation não encontrada pelo ID", ex.getMessage());

            assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());
            assertNull(invitation.getRespondedAt());

            verify(administratorRepository, times(1)).findByEmail(adminEmail);
            verify(invitationRepository, times(1)).findById(invitation.getId());
        }

        @ParameterizedTest
        @EnumSource(value = InvitationStatus.class, names = {"ACCEPTED", "DECLINED", "REVOKED", "EXPIRED", "CANCELLED"})
        void shouldThrowInvitationNotPendingExceptionWhenInvitationIsNotPending(InvitationStatus notAPendingStatus) {
            invitation.setInvitationStatus(notAPendingStatus);

            when(customerTimeService.instant()).thenReturn(Instant.now());
            when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
            when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));

            InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitationService.revokeInvitation(invitation.getId()));

            assertEquals("Status precisa estar pendente para concluir a operação de revoke.", ex.getMessage());

            assertEquals(notAPendingStatus, invitation.getInvitationStatus());
            assertNull(invitation.getRespondedAt());

            verify(administratorRepository, times(1)).findByEmail(adminEmail);
            verify(invitationRepository, times(1)).findById(invitation.getId());
        }
    }

    @Nested
    class resendInvitation {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve reenviar um convite expirado")
            void shouldRenewExpiredInvitation() {
                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                Instant now = Instant.now();

                invitation.setExpiresAt(now.minus(1, ChronoUnit.DAYS));
                invitation.setInvitationStatus(InvitationStatus.EXPIRED);

                Instant newExpiresAt = now.plus(INVITE_EXPIRES_AT);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findById(invitation.getInvitedUserAccountId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenReturn(invitation);
                when(administratorRepository.findByUserAccountId(invitation.getInvitedBy())).thenReturn(Optional.of(administrator));
                when(invitationResponseMapper.toResponse(invitation, administrator.getName(), now)).thenReturn(invitationResponseDTO);

                InvitationResponseDTO result = invitationService.resendInvitation(invitation.getId());

                assertNotNull(result);

                verify(invitationRepository, times(1)).saveAndFlush(invArgCaptor.capture());
                Invitation savedInvValue = invArgCaptor.getValue();

//                assertEquals(newSimpleHashToken, savedInvValue.getVerificationTokenHash());
                assertEquals(newExpiresAt, savedInvValue.getExpiresAt());
                assertEquals(InvitationStatus.PENDING, savedInvValue.getInvitationStatus());
                assertNull(savedInvValue.getRespondedAt());

                assertNotEquals("fake-verification-token-hash", savedInvValue.getVerificationTokenHash());

                // evento
                ArgumentCaptor<InvitationCreatedEvent> invCreatedArgCaptor = ArgumentCaptor.forClass(InvitationCreatedEvent.class);
                verify(eventPublisher, times(1)).publishEvent(invCreatedArgCaptor.capture());
                InvitationCreatedEvent invCreatedArgCaptorValue = invCreatedArgCaptor.getValue();

                String pureToken = invCreatedArgCaptorValue.pureToken();

                assertNotNull(pureToken);

                assertEquals(invitation.getId(), invCreatedArgCaptorValue.invitationId());
                assertEquals(invitation.getInvitedUserAccountId(), invCreatedArgCaptorValue.invitedUserAccountId());
                assertEquals(invitation.getCustomerId(), invCreatedArgCaptorValue.customerId());
                assertEquals(invitation.getTargetUserType(), invCreatedArgCaptorValue.targetUserType());
                assertEquals(invitation.getExpiresAt(), invCreatedArgCaptorValue.expiresAt());

                assertEquals(HmacTokenService.calculateSimpleHash(pureToken), savedInvValue.getVerificationTokenHash());

                verify(administratorRepository, times(1)).findByEmail(adminEmail);
                verify(invitationRepository, times(1)).findById(invitation.getId());
                verify(userAccountRepository, times(1)).findById(invitation.getInvitedUserAccountId());
                verify(administratorRepository, times(1)).findByUserAccountId(invitation.getInvitedBy());
                verify(invitationResponseMapper, times(1)).toResponse(invitation, administrator.getName(), now);

            }

            @Test
            @DisplayName("deve reenviar um convite pendente, extendendo a sua validade")
            void shouldRenewPendingInvitation() {
                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                Instant now = Instant.now();

                invitation.setInvitationStatus(InvitationStatus.PENDING);
                // ainda válido, mas perto de expirar
                invitation.setExpiresAt(now.plus(1, ChronoUnit.HOURS));

                Instant newExpiresAt = now.plus(INVITE_EXPIRES_AT);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findById(invitation.getInvitedUserAccountId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenReturn(invitation);
                when(administratorRepository.findByUserAccountId(invitation.getInvitedBy())).thenReturn(Optional.of(administrator));
                when(invitationResponseMapper.toResponse(invitation, administrator.getName(), now)).thenReturn(invitationResponseDTO);

                invitationService.resendInvitation(invitation.getId());

                verify(invitationRepository, times(1)).saveAndFlush(invArgCaptor.capture());
                Invitation savedInvValue = invArgCaptor.getValue();

                assertEquals(newExpiresAt, savedInvValue.getExpiresAt());
                assertEquals(InvitationStatus.PENDING, savedInvValue.getInvitationStatus());
                assertNotEquals("fake-verification-token-hash", savedInvValue.getVerificationTokenHash());
            }

            @Test
            @DisplayName("deve publicar o evento 'InvitationCreated' com o novo pureToken gerado")
            void shouldPublishInvitationCreatedEventWithPureToken() {
                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                Instant now = Instant.now();

                invitation.setExpiresAt(now.minus(1, ChronoUnit.DAYS));
                invitation.setInvitationStatus(InvitationStatus.EXPIRED);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findById(invitation.getInvitedUserAccountId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenReturn(invitation);
                when(administratorRepository.findByUserAccountId(invitation.getInvitedBy())).thenReturn(Optional.of(administrator));
                when(invitationResponseMapper.toResponse(invitation, administrator.getName(), now)).thenReturn(invitationResponseDTO);

                invitationService.resendInvitation(invitation.getId());

                // evento
                ArgumentCaptor<InvitationCreatedEvent> invCreatedArgCaptor = ArgumentCaptor.forClass(InvitationCreatedEvent.class);
                verify(eventPublisher, times(1)).publishEvent(invCreatedArgCaptor.capture());
                InvitationCreatedEvent invCreatedArgCaptorValue = invCreatedArgCaptor.getValue();

                String pureToken = invCreatedArgCaptorValue.pureToken();

                assertNotNull(pureToken);

                assertEquals(invitation.getId(), invCreatedArgCaptorValue.invitationId());
                assertEquals(invitation.getInvitedUserAccountId(), invCreatedArgCaptorValue.invitedUserAccountId());
                assertEquals(invitation.getCustomerId(), invCreatedArgCaptorValue.customerId());
                assertEquals(invitation.getTargetUserType(), invCreatedArgCaptorValue.targetUserType());
                assertEquals(invitation.getExpiresAt(), invCreatedArgCaptorValue.expiresAt());
            }

            @Test
            @DisplayName("deve responder com o nome original do invitador")
            void shouldReturnResponseWithOriginalInviterName() {
                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                Instant now = Instant.now();

                // quem enviou o convite não é o administrador que está reenviando
                UUID originalInviterId = UUID.randomUUID();
                Administrator originalInviter = new Administrator();
                originalInviter.setName("Admin Original");

                invitation.setInvitedBy(originalInviterId);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findById(invitation.getInvitedUserAccountId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenReturn(invitation);
                when(administratorRepository.findByUserAccountId(originalInviterId)).thenReturn(Optional.of(originalInviter));
                when(invitationResponseMapper.toResponse(invitation, originalInviter.getName(), now)).thenReturn(invitationResponseDTO);

                InvitationResponseDTO result = invitationService.resendInvitation(invitation.getId());

                assertEquals(invitationResponseDTO, result);

                // o reenvio não troca quem convidou
                assertEquals(originalInviterId, invitation.getInvitedBy());

                verify(invitationResponseMapper, times(1)).toResponse(invitation, originalInviter.getName(), now);
            }

            @Test
            @DisplayName("deve responder com nome null quando o perfil de quem convidou não for encontrado")
            void shouldReturnResponseWithNullNameWhenInviterProfileNotFound() {
                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                Instant now = Instant.now();

                // quem enviou o convite não possui mais perfil de administrador
                UUID unknownInviterId = UUID.randomUUID();
                invitation.setInvitedBy(unknownInviterId);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findById(invitation.getInvitedUserAccountId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenReturn(invitation);
                when(administratorRepository.findByUserAccountId(unknownInviterId)).thenReturn(Optional.empty());
                when(invitationResponseMapper.toResponse(invitation, null, now)).thenReturn(invitationResponseDTO);

                InvitationResponseDTO result = invitationService.resendInvitation(invitation.getId());

                assertEquals(invitationResponseDTO, result);

                verify(invitationResponseMapper, times(1)).toResponse(invitation, null, now);

                // a ausência do perfil não impede o reenvio
                verify(eventPublisher, times(1)).publishEvent(any(InvitationCreatedEvent.class));
            }

            @Test
            @DisplayName("deve buscar o perfil de quem convidou antes de publicar o evento")
            void shouldLookUpInviterBeforePublishingEvent() {
                userAccount.setEmailVerified(true);
                userAccount.setEmailVerifiedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                Instant now = Instant.now();

                // quem enviou o convite não é o administrador que está reenviando
                UUID originalInviterId = UUID.randomUUID();
                Administrator originalInviter = new Administrator();
                originalInviter.setName("Admin Original");

                invitation.setInvitedBy(originalInviterId);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findById(invitation.getInvitedUserAccountId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenReturn(invitation);
                when(administratorRepository.findByUserAccountId(originalInviterId)).thenReturn(Optional.of(originalInviter));
                when(invitationResponseMapper.toResponse(invitation, originalInviter.getName(), now)).thenReturn(invitationResponseDTO);

                InvitationResponseDTO result = invitationService.resendInvitation(invitation.getId());

                assertEquals(invitationResponseDTO, result);

                // garante que a ordem está sendo respeitada
                InOrder inOrder = inOrder(administratorRepository, eventPublisher);
                inOrder.verify(administratorRepository).findByUserAccountId(originalInviterId);
                inOrder.verify(eventPublisher).publishEvent(any(InvitationCreatedEvent.class));
            }   
        }
        
        @Nested
        class failureCases {

            @Test
            void shouldThrowInactiveAccountExceptionWhenAdministratorIsInactive() {
                administrator.setStatus(GeneralStatus.INACTIVE);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> invitationService.resendInvitation(invitation.getId()));
                
                assertEquals("Administrador inativo no sistema", ex.getMessage());
                
                verifyNoMoreInteractions(administratorRepository);
                
                verifyNoInteractions(invitationRepository, userAccountRepository, invitationResponseMapper, eventPublisher);
                
            }

            @Test
            void shouldThrowInvitationNotFoundExceptionWhenInvitationDoesNotExist() {
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.empty());

                InvitationNotFoundException ex = assertThrows(InvitationNotFoundException.class, () -> invitationService.resendInvitation(invitation.getId()));

                assertEquals("Invitation não encontrada pelo ID", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, invitationRepository);

                verifyNoInteractions(userAccountRepository, invitationResponseMapper, eventPublisher);

            }

            @Test
            void shouldThrowUserNotInvitableExceptionWhenInviteeNotFound() {
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.empty());

                UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> invitationService.resendInvitation(invitation.getId()));

                assertEquals("UserAccount não encontrado", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, invitationRepository, userAccountRepository);

                verifyNoInteractions(invitationResponseMapper, eventPublisher);

            }

            @Test
            void shouldThrowUserNotInvitableExceptionWhenInviteeEmailIsNotVerified() {
                userAccount.setEmailVerified(false);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> invitationService.resendInvitation(invitation.getId()));

                assertEquals("Não foi possível convidar este usuário", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, invitationRepository, userAccountRepository);

                verifyNoInteractions(invitationResponseMapper, eventPublisher);

            }

            @Test
            void shouldThrowUserNotInvitableExceptionWhenInviteeAlreadyHasProfile() {
                userAccount.setUserAccountType(UserAccountType.STUDENT);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> invitationService.resendInvitation(invitation.getId()));

                assertEquals("Não foi possível convidar este usuário", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, invitationRepository, userAccountRepository);

                verifyNoInteractions(invitationResponseMapper, eventPublisher);
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = {"ACCEPTED", "DECLINED", "REVOKED", "CANCELLED"})
            @DisplayName("deve lançar exception quando o status do invite indica que não pode realizar o reenvio")
            void shouldThrowInvalidInvitationProcessExceptionWhenInvitationCannotBeRenewed(InvitationStatus status) {
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                invitation.setInvitationStatus(status);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                InvalidInvitationProcessException ex = assertThrows(InvalidInvitationProcessException.class, () -> invitationService.resendInvitation(invitation.getId()));

                assertEquals("Status precisa obrigatoriamente ser pending ou expired para a operação de renew", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, invitationRepository, userAccountRepository);

                verifyNoInteractions(invitationResponseMapper, eventPublisher);
            }

            @Test
            @DisplayName("valida a violação da constraint no banco de dados quando um convite expirado está sendo reenviado outro pendente para o mesmo usuário, e no mesmo customer")
            void shouldThrowDuplicatePendingInvitationExceptionWhenAnotherPendingExists() {
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                invitation.setInvitationStatus(InvitationStatus.EXPIRED);
                invitation.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));

                // simula o erro do banco, o nome da constraint vem na causa da exception
                DataIntegrityViolationException constraintViolation = new DataIntegrityViolationException("could not execute statement", new RuntimeException("duplicate key value violates unique constraint \"ux_invitations_pending_customer_user\""));

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenThrow(constraintViolation);

                DuplicatePendingInvitationException ex = assertThrows(DuplicatePendingInvitationException.class, () -> invitationService.resendInvitation(invitation.getId()));

                assertEquals("Já existe um convite pendente para este usuário", ex.getMessage());

                verify(invitationRepository, times(1)).saveAndFlush(invitation);
                verifyNoMoreInteractions(administratorRepository, invitationRepository, userAccountRepository);

                verifyNoInteractions(invitationResponseMapper, eventPublisher);
            }

            @Test
            @DisplayName("deve relançar a exception original quando a violação for de outra constraint")
            void shouldRethrowOtherDataIntegrityViolationsUnchanged() {
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                invitation.setInvitationStatus(InvitationStatus.EXPIRED);
                invitation.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));

                // violação de uma constraint que não é a de convite pendente duplicado
                DataIntegrityViolationException otherViolation = new DataIntegrityViolationException("could not execute statement", new RuntimeException("duplicate key value violates unique constraint \"other_constraint\""));

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(invitationRepository.findById(invitation.getId())).thenReturn(Optional.of(invitation));
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.saveAndFlush(invitation)).thenThrow(otherViolation);

                DataIntegrityViolationException ex = assertThrows(DataIntegrityViolationException.class, () -> invitationService.resendInvitation(invitation.getId()));

                // a mesma exception é relançada, sem ser traduzida ou encapsulada
                assertSame(otherViolation, ex);

                verify(invitationRepository, times(1)).saveAndFlush(invitation);
                verifyNoMoreInteractions(administratorRepository, invitationRepository, userAccountRepository);

                verifyNoInteractions(invitationResponseMapper, eventPublisher);
            }
        }
    }

    @Nested
    class listMyPendingInvitations {

        @BeforeEach
        void setUp() {
            userAccount.setUserAccountType(UserAccountType.UNASSIGNED);
        }

        @Nested
        class successCases {

            @Test
            void shouldReturnPendingInvitationsWithCustomerAndInviterNames() throws JsonProcessingException {
                Instant now = Instant.now();

                /*
                * json fictício: a estrutura nao é essa de fato
                * */
                ObjectMapper objMapper = new ObjectMapper();
                JsonNode structuredJsonMock = objMapper.readTree("{\"nome\":\"João\",\"idade\":30}");

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.findMyPendingInvitations(userAccount.getId(), now)).thenReturn(List.of(invitation));
                when(customerRepository.findAllById(anyCollection())).thenReturn(List.of(customer));
                when(administratorRepository.findAllByUserAccountIdInIgnoringTenant(anyCollection())).thenReturn(List.of(administrator));
                when(objectMapper.readTree(invitation.getProfileData())).thenReturn(structuredJsonMock);

                List<MyInvitationResponseDTO> result = invitationService.listMyPendingInvitations();

                assertNotNull(result);
                assertFalse(result.isEmpty());

                MyInvitationResponseDTO invResult = result.getFirst();

                assertEquals(invitation.getId(), invResult.id());
                assertEquals(invitation.getCustomerId(), invResult.customerId());
                assertEquals(customer.getName(), invResult.customerName());
                assertEquals(invitation.getTargetUserType(), invResult.targetUserType());
                assertEquals(administrator.getName(), invResult.invitedByName());
                assertNotNull(invResult.profileData());
                assertNotNull(invResult.createdAt());
                assertNotNull(invResult.expiresAt());

                verify(userAccountRepository, times(1)).findUserByEmail(userAccount.getEmail());
                verify(invitationRepository, times(1)).findMyPendingInvitations(userAccount.getId(), now);
                verify(customerRepository, times(1)).findAllById(anyCollection());
                verify(administratorRepository, times(1)).findAllByUserAccountIdInIgnoringTenant(anyCollection());

                verify(objectMapper, times(1)).readTree(invitation.getProfileData());

            }

            @Test
            @DisplayName("deve buscar os convites pendentes do usuário usando o instante atual")
            void shouldQueryPendingInvitationsWithCurrentInstant() {
                // instante fixo, diferente do horário real, para provar que vem do customerTimeService
                Instant now = Instant.parse("2026-01-15T12:00:00Z");

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.findMyPendingInvitations(any(), any())).thenReturn(List.of());

                invitationService.listMyPendingInvitations();

                verify(customerTimeService, times(1)).instant();
                verify(invitationRepository, times(1)).findMyPendingInvitations(userAccount.getId(), now);
                verifyNoMoreInteractions(invitationRepository);
            }

            @Test
            void shouldParseProfileDataAsJson() throws JsonProcessingException {
                Instant now = Instant.now();
                
                ObjectMapper objMapper = new ObjectMapper();
                JsonNode structuredJsonMock = objMapper.readTree("{\"targetUserType\":\"STUDENT\"}");

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.findMyPendingInvitations(userAccount.getId(), now)).thenReturn(List.of(invitation));
                when(customerRepository.findAllById(anyCollection())).thenReturn(List.of(customer));
                when(administratorRepository.findAllByUserAccountIdInIgnoringTenant(anyCollection())).thenReturn(List.of(administrator));
                when(objectMapper.readTree(invitation.getProfileData())).thenReturn(structuredJsonMock);

                List<MyInvitationResponseDTO> result = invitationService.listMyPendingInvitations();

                assertNotNull(result);
                assertFalse(result.isEmpty());

                MyInvitationResponseDTO invResult = result.getFirst();

                assertEquals(structuredJsonMock, invResult.profileData());

                verify(objectMapper, times(1)).readTree(invitation.getProfileData());

            }

            @Test
            void shouldReturnNullProfileDataWhenInvitationHasNone() {
                Instant now = Instant.now();

                invitation.setProfileData(null);

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.findMyPendingInvitations(userAccount.getId(), now)).thenReturn(List.of(invitation));
                when(customerRepository.findAllById(anyCollection())).thenReturn(List.of(customer));
                when(administratorRepository.findAllByUserAccountIdInIgnoringTenant(anyCollection())).thenReturn(List.of(administrator));

                List<MyInvitationResponseDTO> result = invitationService.listMyPendingInvitations();

                assertNotNull(result);
                assertFalse(result.isEmpty());

                MyInvitationResponseDTO invResult = result.getFirst();

                assertNull(invResult.profileData());

                // sem profileData, não há json para ler
                verifyNoInteractions(objectMapper);

            }

            @Test
            @DisplayName("deve retornar o convite com nomes null quando o customer e quem convidou não forem encontrados")
            void shouldReturnNullNamesWhenCustomerOrInviterNotFound() {
                Instant now = Instant.now();

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.findMyPendingInvitations(userAccount.getId(), now)).thenReturn(List.of(invitation));
                when(customerRepository.findAllById(Set.of(invitation.getCustomerId()))).thenReturn(List.of());
                when(administratorRepository.findAllByUserAccountIdInIgnoringTenant(Set.of(invitation.getInvitedBy()))).thenReturn(List.of());

                List<MyInvitationResponseDTO> result = invitationService.listMyPendingInvitations();

                // o convite continua na listagem, apenas sem os nomes
                assertEquals(1, result.size());

                MyInvitationResponseDTO invResult = result.getFirst();

                assertNull(invResult.customerName());
                assertNull(invResult.invitedByName());

                assertEquals(invitation.getId(), invResult.id());
                assertEquals(invitation.getCustomerId(), invResult.customerId());
            }

            @Test
            void shouldReturnEmptyListWhenUserIsNotUnassigned() {
                userAccount.setUserAccountType(UserAccountType.STUDENT);

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);

                List<MyInvitationResponseDTO> result = invitationService.listMyPendingInvitations();

                assertTrue(result.isEmpty());

                verifyNoMoreInteractions(userAccountRepository);

                verifyNoInteractions(invitationRepository, customerRepository, administratorRepository, objectMapper);

            }

            @Test
            void shouldReturnEmptyListWithoutLookupsWhenThereAreNoPendingInvitations() {
                Instant now = Instant.now();

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.findMyPendingInvitations(userAccount.getId(), now)).thenReturn(List.of());

                List<MyInvitationResponseDTO> result = invitationService.listMyPendingInvitations();

                assertTrue(result.isEmpty());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository, customerRepository);

                verifyNoInteractions(administratorRepository, objectMapper);

            }
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenUserNotFound() {
            when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> invitationService.listMyPendingInvitations());
            
            assertEquals("User não encontrado", ex.getMessage());

            verifyNoMoreInteractions(userAccountRepository);

            verifyNoInteractions(invitationRepository, customerRepository, administratorRepository, objectMapper);
        }

        @Test
        @DisplayName("deve lançar exception quando o profileData do convite estiver corrompido")
        void shouldThrowIllegalStateExceptionWhenProfileDataIsCorrupted() throws JsonProcessingException {
            Instant now = Instant.now();

            String corruptedProfileData = "{\"targetUserType\":";
            invitation.setProfileData(corruptedProfileData);

            // erro real do Jackson ao ler o json corrompido
            JsonProcessingException parseError = assertThrows(JsonProcessingException.class, () -> new ObjectMapper().readTree(corruptedProfileData));

            when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
            when(customerTimeService.instant()).thenReturn(now);
            when(invitationRepository.findMyPendingInvitations(userAccount.getId(), now)).thenReturn(List.of(invitation));
            when(customerRepository.findAllById(anyCollection())).thenReturn(List.of(customer));
            when(administratorRepository.findAllByUserAccountIdInIgnoringTenant(anyCollection())).thenReturn(List.of(administrator));
            when(objectMapper.readTree(corruptedProfileData)).thenThrow(parseError);

            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> invitationService.listMyPendingInvitations());

            assertEquals("profileData inválido no convite", ex.getMessage());

            // a causa original é preservada para facilitar a investigação
            assertSame(parseError, ex.getCause());
        }
    }

    @Nested
    class acceptInvitation {
        private RefreshTokenService.RefreshSession refreshSession;
        private IssuedTokens issuedTokens;

        @BeforeEach
        void setUp() {
            Instant issuedAt = Instant.now();
            Instant refreshExpiresAt = issuedAt.plus(7, ChronoUnit.DAYS);

            refreshSession = new RefreshTokenService.RefreshSession(UUID.randomUUID(), UUID.randomUUID(), refreshExpiresAt);

            issuedTokens = new IssuedTokens("fake-access-token", issuedAt.plus(15, ChronoUnit.MINUTES), "fake-refresh-token", refreshExpiresAt, issuedAt);
        }

        @Nested
        class successCases {
            private UUID profileId;
            private Instant now;
            private TargetUserType expectedType;

            // cenário base: convite pendente e válido, aceito por um usuário sem perfil
            @BeforeEach
            void setUpValidAcceptance() {
                profileId = UUID.randomUUID();
                now = Instant.now();
                expectedType = TargetUserType.ADMINISTRATOR;

                invitation.setTargetUserType(expectedType);

                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);
                userAccount.setPermissions(Set.of(new Permissions("ROLE_ADMIN")));

                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));
                when(creator.create(invitation, userAccount)).thenReturn(profileId);
                when(customerRepository.findById(invitation.getCustomerId())).thenReturn(Optional.of(customer));
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(userAccount.getId(), List.of("ROLE_ADMIN"), invitation.getCustomerId(), refreshSession)).thenReturn(issuedTokens);
            }

            @Test
            @DisplayName("deve retornar os tokens e o contexto do perfil")
            void shouldReturnTokensAndProfileContext() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                assertEquals(InvitationStatus.ACCEPTED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());

                assertEquals(expectedType.getUserAccountType(), result.userAccountType());
                assertEquals(issuedTokens.accessToken(), result.accessToken());
                assertEquals(issuedTokens.refreshToken(), result.refreshToken());
                assertEquals(profileId, result.profileId());
                assertEquals(invitation.getCustomerId(), result.customerId());
                assertEquals(invitation.getInvitedBy(), result.invitedById());
                assertEquals(customer.getName(), result.customerName());
                assertEquals(GeneralStatus.ACTIVE, result.profileStatus());

                verify(customerTimeService, times(1)).instant();
                verify(userAccountRepository, times(1)).findByEmailForUpdate(userAccount.getEmail());
                verify(invitationRepository, times(1)).findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId());
                verify(customerAccessGuard, times(1)).assertActive(invitation.getCustomerId());
                verify(creator, times(1)).create(invitation, userAccount);
                verify(permissionsService, times(1)).assignPermissions(userAccount, expectedType.getUserAccountType());
                verify(customerRepository, times(1)).findById(invitation.getCustomerId());
                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), List.of("ROLE_ADMIN"), invitation.getCustomerId(), refreshSession);

                verify(invitationRepository, times(1)).cancelOtherPendingInvitations(userAccount.getId(), invitation.getId(), now);

                /*
                * InvitationAcceptedEvent
                * */
                ArgumentCaptor<InvitationAcceptedEvent> invAcceptArgCaptor = ArgumentCaptor.forClass(InvitationAcceptedEvent.class);
                verify(eventPublisher, times(1)).publishEvent(invAcceptArgCaptor.capture());
                InvitationAcceptedEvent invAcceptArgCaptorValue = invAcceptArgCaptor.getValue();

                assertEquals(invitation.getId(), invAcceptArgCaptorValue.invitationId());
                assertEquals(invitation.getCustomerId(), invAcceptArgCaptorValue.customerId());
                assertEquals(invitation.getInvitedBy(), invAcceptArgCaptorValue.invitedBy());
                assertEquals(userAccount.getId(), invAcceptArgCaptorValue.userAccountId());
                assertEquals(now, invAcceptArgCaptorValue.acceptedInvitationAt());

                /*
                * ClearRestrictionCacheEvent
                * */
                ArgumentCaptor<ClearRestrictionCacheEvent> clearRestrictionCacheArgCaptor = ArgumentCaptor.forClass(ClearRestrictionCacheEvent.class);
                verify(eventPublisher, times(1)).publishEvent(clearRestrictionCacheArgCaptor.capture());
                ClearRestrictionCacheEvent clearCacheCaptorValue = clearRestrictionCacheArgCaptor.getValue();

                assertEquals(userAccount.getId(), clearCacheCaptorValue.userAccountId());
            }

            @Test
            @DisplayName("deve passar a entidade de invite e o useraccount para a interface ProfileCreator")
            void shouldPassInvitationAndUserToProfileCreator() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                assertEquals(profileId, result.profileId());

                verify(creator, times(1)).create(invitation, userAccount);
            }

            @Test
            @DisplayName("deve atualizar o tipo da conta e atribuir as permissões")
            void shouldUpdateAccountTypeAndAssignPermissions() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                assertEquals(expectedType.getUserAccountType(), result.userAccountType());
                assertTrue(userAccount.getRoles().contains("ROLE_ADMIN"));

                verify(creator, times(1)).create(invitation, userAccount);
                verify(permissionsService, times(1)).assignPermissions(userAccount, expectedType.getUserAccountType());
            }

            @Test
            @DisplayName("deve atualizar o convite como aceito")
            void shouldMarkInvitationAsAccepted() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                assertEquals(InvitationStatus.ACCEPTED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());
            }

            @Test
            @DisplayName("deve inicar uma nova sessão e emitir os tokens com o customer do convite")
            void shouldStartNewSessionAndIssueTokensWithInvitationCustomer() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                assertEquals(InvitationStatus.ACCEPTED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());

                assertEquals(expectedType.getUserAccountType(), result.userAccountType());
                assertEquals(issuedTokens.accessToken(), result.accessToken());
                assertEquals(issuedTokens.refreshToken(), result.refreshToken());

                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                verify(jwtTokenProvider, times(1)).issueTokens(userAccount.getId(), List.of("ROLE_ADMIN"), invitation.getCustomerId(), refreshSession);
            }

            @Test
            @DisplayName("deve cancelar os outros convites pendentes")
            void shouldCancelOtherPendingInvitations() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                verify(invitationRepository, times(1)).cancelOtherPendingInvitations(userAccount.getId(), invitation.getId(), now);
            }

            @Test
            @DisplayName("deve publicar o evento de limpar cache de restrição remanescente")
            void shouldPublishAcceptedAndClearRestrictionCacheEvents() {
                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertNotNull(result);

                /*
                 * ClearRestrictionCacheEvent
                 * */
                ArgumentCaptor<ClearRestrictionCacheEvent> clearRestrictionCacheArgCaptor = ArgumentCaptor.forClass(ClearRestrictionCacheEvent.class);
                verify(eventPublisher, times(1)).publishEvent(clearRestrictionCacheArgCaptor.capture());
                ClearRestrictionCacheEvent clearCacheCaptorValue = clearRestrictionCacheArgCaptor.getValue();

                assertEquals(userAccount.getId(), clearCacheCaptorValue.userAccountId());
            }

            @Test
            @DisplayName("deve aceitar o convite que expira exatamente no instante do aceite")
            void shouldAcceptInvitationExpiringExactlyNow() {
                invitation.setExpiresAt(now);

                InvitationAcceptResponseDTO result = invitationService.acceptInvitation(invitation.getId(), expectedType, creator);

                assertEquals(profileId, result.profileId());

                assertEquals(InvitationStatus.ACCEPTED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve propagar exception de acesso negado quando o usuário não esta autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(creator, userAccountRepository, invitationRepository, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            void shouldThrowAccessDeniedExceptionWhenUserAccountNotFound() {
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.empty());

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));
                
                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository);
                
                verifyNoInteractions(creator, invitationRepository, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            void shouldThrowEmailNotVerifiedExceptionWhenEmailIsNotVerified() {
                userAccount.setEmailVerified(false);

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));

                EmailNotVerifiedException ex = assertThrows(EmailNotVerifiedException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertEquals("Email não verificado.", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository);

                verifyNoInteractions(creator, invitationRepository, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);

            }

            @Test
            @DisplayName("deve lançar exception quando o convite não pertence ao user")
            void shouldThrowInvitationNotFoundExceptionWhenInvitationDoesNotBelongToUser() {
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.empty());

                InvitationNotFoundException ex = assertThrows(InvitationNotFoundException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertEquals("Convite não encontrado", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);

            }

            @Test
            @DisplayName("deve propagar a exception quando o customer do convite não for encontrado")
            void shouldPropagateCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                CustomerNotFoundException customerNotFound = new CustomerNotFoundException("Customer não encontrado");

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));
                doThrow(customerNotFound).when(customerAccessGuard).assertActive(invitation.getCustomerId());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertSame(customerNotFound, ex);
                assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            @DisplayName("deve bloquear o aceite quando o customer do convite estiver inativo")
            void shouldThrowBusinessRuleExceptionWhenCustomerIsInactive() {
                // convite e usuário válidos, para que apenas o customer inativo impeça o aceite
                invitation.setTargetUserType(TargetUserType.ADMINISTRATOR);
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                BusinessRuleException customerDeactivated = new BusinessRuleException(BusinessErrorCode.CUSTOMER_DEACTIVATED, Map.of());

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));
                doThrow(customerDeactivated).when(customerAccessGuard).assertActive(invitation.getCustomerId());

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertSame(customerDeactivated, ex);

                // o convite continua pendente e o usuário permanece sem perfil
                assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());
                assertEquals(UserAccountType.UNASSIGNED, userAccount.getUserAccountType());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                // nenhum perfil criado, sessão aberta, token emitido ou evento publicado
                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = {"ACCEPTED", "DECLINED", "REVOKED", "EXPIRED", "CANCELLED"})
            void shouldThrowInvitationNotPendingExceptionWhenInvitationIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertEquals("O convite não está mais pendente.", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            void shouldThrowInvitationExpiredExceptionWhenInvitationIsExpired() {
                invitation.setExpiresAt(Instant.now().minus(15, ChronoUnit.MINUTES));
                
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationExpiredException ex = assertThrows(InvitationExpiredException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertEquals("O convite expirou", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando os tipos não forem compatíveis")
            void shouldThrowInvitationRoleMismatchExceptionWhenTypeDoesNotMatch() {
                TargetUserType differentTargetUserType = TargetUserType.STUDENT;
                invitation.setTargetUserType(TargetUserType.ADMINISTRATOR);
                
                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationRoleMismatchException ex = assertThrows(InvitationRoleMismatchException.class, () -> invitationService.acceptInvitation(invitation.getId(), differentTargetUserType, creator));

                assertEquals("O convite não corresponde a esse tipo de perfil", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            void shouldThrowUserAlreadyHasProfileExceptionWhenUserIsNotUnassigned() {
                invitation.setTargetUserType(TargetUserType.ADMINISTRATOR);
                userAccount.setUserAccountType(UserAccountType.DRIVER);

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                UserAlreadyHasProfileException ex = assertThrows(UserAlreadyHasProfileException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertEquals("O usuário já possui um perfil vinculado", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(creator, permissionsService, customerRepository, refreshTokenService, jwtTokenProvider, eventPublisher);
            }

            @Test
            @DisplayName("deve propagar a exception quando a interface 'ProfileCreator' falhar")
            void shouldPropagateExceptionWhenProfileCreationFails() {
                invitation.setTargetUserType(TargetUserType.ADMINISTRATOR);
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                RuntimeException creationError = new RuntimeException("falha ao criar o perfil");

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));
                when(creator.create(invitation, userAccount)).thenThrow(creationError);

                RuntimeException ex = assertThrows(RuntimeException.class, () -> invitationService.acceptInvitation(invitation.getId(), TargetUserType.ADMINISTRATOR, creator));

                assertSame(creationError, ex);
                assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(permissionsService, customerRepository, refreshTokenService, jwtTokenProvider,eventPublisher);
            }
        }
    }

    @Nested
    class declineInvitation {

        @Test
        void shouldDeclineInvitationAndPublishEvent() {
            Instant now = Instant.now();

            when(customerTimeService.instant()).thenReturn(now);
            when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
            when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

            invitationService.declineInvitation(invitation.getId());

            verify(userAccountRepository, times(1)).findUserByEmail(userAccount.getEmail());
            verify(invitationRepository, times(1)).findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId());

            assertEquals(InvitationStatus.DECLINED, invitation.getInvitationStatus());
            assertEquals(now, invitation.getRespondedAt());

            ArgumentCaptor<InvitationDeclinedEvent> invDeclineArgCaptor = ArgumentCaptor.forClass(InvitationDeclinedEvent.class);
            verify(eventPublisher, times(1)).publishEvent(invDeclineArgCaptor.capture());
            InvitationDeclinedEvent eventValue = invDeclineArgCaptor.getValue();

            assertEquals(invitation.getId(), eventValue.invitationId());
            assertEquals(invitation.getCustomerId(), eventValue.customerId());
            assertEquals(invitation.getInvitedBy(), eventValue.invitedById());
            assertEquals(invitation.getInvitedUserAccountId(), eventValue.invitedUserAccountId());
        }

        @Nested
        class failureCases {

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> invitationService.declineInvitation(invitation.getId()));
                
                assertEquals("Usuário não autenticado", ex.getMessage());
                
                verifyNoInteractions(userAccountRepository, invitationRepository, eventPublisher);
            }

            @Test
            void shouldThrowAccessDeniedExceptionWhenUserNotFound() {
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> invitationService.declineInvitation(invitation.getId()));
                
                assertEquals("User não encontrado", ex.getMessage());
                
                verifyNoMoreInteractions(userAccountRepository);
                
                verifyNoInteractions(invitationRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o convite não pertencer ao usuário")
            void shouldThrowInvitationNotFoundExceptionWhenInvitationDoesNotBelongToUser() {
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.empty());

                InvitationNotFoundException ex = assertThrows(InvitationNotFoundException.class, () -> invitationService.declineInvitation(invitation.getId()));

                assertEquals("Nenhum convite encontrado", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(eventPublisher);
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = {"ACCEPTED", "DECLINED", "REVOKED", "EXPIRED", "CANCELLED"})
            @DisplayName("deve lançar exception quando o convite não estiver mais pendente")
            void shouldThrowInvitationNotPendingExceptionWhenInvitationIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitationService.declineInvitation(invitation.getId()));

                assertEquals("O convite não está pendente", ex.getMessage());

                // o convite não é alterado
                assertEquals(status, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o convite estiver pendente, mas já expirado")
            void shouldThrowInvitationExpiredExceptionWhenInvitationIsExpired() {
                Instant now = Instant.now();

                invitation.setExpiresAt(now.minus(15, ChronoUnit.MINUTES));

                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.findByIdAndInvitedUserAccountIdIgnoringTenant(invitation.getId(), userAccount.getId())).thenReturn(Optional.of(invitation));

                InvitationExpiredException ex = assertThrows(InvitationExpiredException.class, () -> invitationService.declineInvitation(invitation.getId()));

                assertEquals("Convite expirado", ex.getMessage());

                // o convite não é alterado
                assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());

                verifyNoMoreInteractions(userAccountRepository, invitationRepository);

                verifyNoInteractions(eventPublisher);
            }
        }
    }

    @Nested
    class sendInvitation {
        
        @Nested
        class successCases {
            private Instant now;
            private UserAccount invitee;
            private InvitationProfileData profileData;
            private String profileDataJson;

            @BeforeEach
            void setUpValidInvitation() throws JsonProcessingException {
                now = Instant.now();

                invitee = new UserAccount();
                invitee.setId(UUID.randomUUID());
                invitee.setEmail("convidado@gmail.com");
                invitee.setEmailVerified(true);
                invitee.setUserAccountType(UserAccountType.UNASSIGNED);

                profileData = new StudentInvitationDTO(Set.of(Shift.MORNING));
                // json gerado por um ObjectMapper real, para usar o formato que vai para o banco
                profileDataJson = new ObjectMapper().writeValueAsString(profileData);

                when(customerTimeService.instant()).thenReturn(now);
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(invitee.getEmail())).thenReturn(invitee);
                when(objectMapper.writeValueAsString(profileData)).thenReturn(profileDataJson);
                // devolve o próprio convite criado pelo service
                when(invitationRepository.saveAndFlush(any(Invitation.class))).thenAnswer(call -> call.getArgument(0));
                when(invitationResponseMapper.toResponse(any(Invitation.class), eq(administrator.getName()), eq(now))).thenReturn(invitationResponseDTO);
            }

            @Test
            @DisplayName("deve criar um convite pendente com os campos esperados")
            void shouldCreatePendingInvitationWithExpectedFields() {
                InvitationResponseDTO result = invitationService.sendInvitation(invitee.getEmail(), profileData);

                assertEquals(invitationResponseDTO, result);

                verify(invitationRepository, times(1)).saveAndFlush(invArgCaptor.capture());
                Invitation savedInvitation = invArgCaptor.getValue();

                assertEquals(invitee.getId(), savedInvitation.getInvitedUserAccountId());
                assertEquals(invitee.getEmail(), savedInvitation.getInvitedIdentifier());
                assertEquals(administrator.getCustomerId(), savedInvitation.getCustomerId());
                assertEquals(administrator.getUserAccount().getId(), savedInvitation.getInvitedBy());
                assertEquals(TargetUserType.STUDENT, savedInvitation.getTargetUserType());
                assertEquals(profileDataJson, savedInvitation.getProfileData());
                assertEquals(InvitationStatus.PENDING, savedInvitation.getInvitationStatus());
                assertEquals(now, savedInvitation.getCreatedAt());
                assertEquals(now.plus(INVITE_EXPIRES_AT), savedInvitation.getExpiresAt());
                assertNull(savedInvitation.getRespondedAt());

                // o hash salvo corresponde ao token enviado no evento
                ArgumentCaptor<InvitationCreatedEvent> eventCaptor = ArgumentCaptor.forClass(InvitationCreatedEvent.class);
                verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());

                assertEquals(HmacTokenService.calculateSimpleHash(eventCaptor.getValue().pureToken()), savedInvitation.getVerificationTokenHash());

                // a resposta é montada a partir do convite salvo
                verify(invitationResponseMapper, times(1)).toResponse(savedInvitation, administrator.getName(), now);
            }

            @Test
            void shouldNormalizeInviteeEmailBeforeLookup() {
                String unFormattedEmail = "Convidado@GMAIL.com";

                InvitationResponseDTO result = invitationService.sendInvitation(unFormattedEmail, profileData);

                assertEquals(invitationResponseDTO, result);

                verify(invitationRepository, times(1)).saveAndFlush(invArgCaptor.capture());
                Invitation savedInvitation = invArgCaptor.getValue();

                assertEquals(invitee.getEmail(), savedInvitation.getInvitedIdentifier());
            }

            @Test
            void shouldStoreTokenHashAndSendPureTokenInEvent() {
                InvitationResponseDTO result = invitationService.sendInvitation(invitee.getEmail(), profileData);

                assertEquals(invitationResponseDTO, result);

                verify(invitationRepository, times(1)).saveAndFlush(invArgCaptor.capture());
                Invitation savedInvitation = invArgCaptor.getValue();

                // o hash salvo corresponde ao token enviado no evento
                ArgumentCaptor<InvitationCreatedEvent> eventCaptor = ArgumentCaptor.forClass(InvitationCreatedEvent.class);
                verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());

                assertEquals(HmacTokenService.calculateSimpleHash(eventCaptor.getValue().pureToken()), savedInvitation.getVerificationTokenHash());
            }

            @Test
            @DisplayName("deve salvar os dados do perfil no convite como json")
            void shouldSerializeProfileDataAsJson() throws JsonProcessingException {
                invitationService.sendInvitation(invitee.getEmail(), profileData);

                verify(objectMapper, times(1)).writeValueAsString(profileData);
                verify(invitationRepository, times(1)).saveAndFlush(invArgCaptor.capture());

                // apenas os dados do perfil: o targetUserType não entra no json
                assertEquals("{\"studentShifts\":[\"MORNING\"]}", invArgCaptor.getValue().getProfileData());
            }

            @Test
            @DisplayName("deve responder com o nome do administrador que enviou o convite")
            void shouldReturnResponseWithAdministratorName() {
                InvitationResponseDTO result = invitationService.sendInvitation(invitee.getEmail(), profileData);

                assertEquals(invitationResponseDTO, result);
                assertEquals(administrator.getName(), result.invitedByName());

                verify(invitationResponseMapper, times(1)).toResponse(any(Invitation.class), eq(administrator.getName()), eq(now));
            }
        }
        
        @Nested
        class failureCases {
            private InvitationProfileData profileData;

            @BeforeEach
            void setUp() throws JsonProcessingException {
                profileData = new StudentInvitationDTO(Set.of(Shift.MORNING));
//                profileDataJson = new ObjectMapper().writeValueAsString(profileData);
            }

            @Test
            @DisplayName("deve lançar exception quando o convidado não for encontrado")
            void shouldThrowUserNotInvitableExceptionWhenInviteeNotFound() {
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(null);

                UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> invitationService.sendInvitation(userAccount.getEmail(), profileData));

                assertEquals("Não foi possível convidar este usuário", ex.getMessage());

                verify(administratorRepository,times(1)).findByEmail(adminEmail);

                verifyNoMoreInteractions(userAccountRepository);
                verifyNoInteractions(objectMapper, eventPublisher, invitationResponseMapper, invitationRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o e-mail do convidado não estiver verificado")
            void shouldThrowUserNotInvitableExceptionWhenInviteeEmailIsNotVerified() {
                // sem perfil, para que o e-mail não verificado seja o único motivo do bloqueio
                UserAccount invitee = new UserAccount();
                invitee.setId(UUID.randomUUID());
                invitee.setEmail("convidado@gmail.com");
                invitee.setEmailVerified(false);
                invitee.setUserAccountType(UserAccountType.UNASSIGNED);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(invitee.getEmail())).thenReturn(invitee);

                UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> invitationService.sendInvitation(invitee.getEmail(), profileData));

                assertEquals("Não foi possível convidar este usuário", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, userAccountRepository);
                verifyNoInteractions(objectMapper, eventPublisher, invitationResponseMapper, invitationRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o convidado já tiver um perfil")
            void shouldThrowUserNotInvitableExceptionWhenInviteeAlreadyHasProfile() {
                userAccount.setUserAccountType(UserAccountType.ADMINISTRATOR);
                
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);

                UserNotInvitableException ex = assertThrows(UserNotInvitableException.class, () -> invitationService.sendInvitation(userAccount.getEmail(), profileData));

                assertEquals("Não foi possível convidar este usuário", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, userAccountRepository);
                verifyNoInteractions(objectMapper, eventPublisher, invitationResponseMapper, invitationRepository);
            }

            @Test
            @DisplayName("deve garantir que, para os casos de recusa de invite por divergências props da conta, a mensagem seja a mesma")
            void shouldUseSameMessageForAllNotInvitableCases() {
                String notFoundEmail = "inexistente@gmail.com";

                UserAccount notVerified = new UserAccount();
                notVerified.setId(UUID.randomUUID());
                notVerified.setEmail("naoverificado@gmail.com");
                notVerified.setEmailVerified(false);
                notVerified.setUserAccountType(UserAccountType.UNASSIGNED);

                UserAccount withProfile = new UserAccount();
                withProfile.setId(UUID.randomUUID());
                withProfile.setEmail("comperfil@gmail.com");
                withProfile.setEmailVerified(true);
                withProfile.setUserAccountType(UserAccountType.STUDENT);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(notFoundEmail)).thenReturn(null);
                when(userAccountRepository.findUserByEmail(notVerified.getEmail())).thenReturn(notVerified);
                when(userAccountRepository.findUserByEmail(withProfile.getEmail())).thenReturn(withProfile);

                UserNotInvitableException notFoundEx = assertThrows(UserNotInvitableException.class, () -> invitationService.sendInvitation(notFoundEmail, profileData));
                UserNotInvitableException notVerifiedEx = assertThrows(UserNotInvitableException.class, () -> invitationService.sendInvitation(notVerified.getEmail(), profileData));
                UserNotInvitableException withProfileEx = assertThrows(UserNotInvitableException.class, () -> invitationService.sendInvitation(withProfile.getEmail(), profileData));

                // a mensagem não pode revelar se o e-mail existe nem a situação da conta
                String expectedMessage = "Não foi possível convidar este usuário";

                assertAll(
                        () -> assertEquals(expectedMessage, notFoundEx.getMessage()),
                        () -> assertEquals(expectedMessage, notVerifiedEx.getMessage()),
                        () -> assertEquals(expectedMessage, withProfileEx.getMessage())
                );

                verifyNoInteractions(objectMapper, eventPublisher, invitationResponseMapper, invitationRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando um convite pendente já existe para aquele usuário")
            void shouldThrowDuplicatePendingInvitationExceptionWhenPendingAlreadyExists() {
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(userAccount.getEmail())).thenReturn(userAccount);
                when(invitationRepository.existsByCustomerIdAndInvitedUserAccountIdAndInvitationStatus(invitation.getCustomerId(), invitation.getInvitedUserAccountId(), InvitationStatus.PENDING))
                        .thenReturn(true);
                
                DuplicatePendingInvitationException ex = assertThrows(DuplicatePendingInvitationException.class, () -> invitationService.sendInvitation(userAccount.getEmail(), profileData));

                assertEquals("Já existe um convite pendente para este usuário", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository, userAccountRepository, invitationRepository);
                verifyNoInteractions(objectMapper, eventPublisher, invitationResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception de duplicidade quando outro convite pendente for criado ao mesmo tempo")
            void shouldThrowDuplicatePendingInvitationExceptionOnConcurrentCreation() {
                UserAccount invitee = new UserAccount();
                invitee.setId(UUID.randomUUID());
                invitee.setEmail("convidado@gmail.com");
                invitee.setEmailVerified(true);
                invitee.setUserAccountType(UserAccountType.UNASSIGNED);

                // simula o erro do banco: outro admin salvou um convite pendente entre a checagem e o save
                DataIntegrityViolationException constraintViolation = new DataIntegrityViolationException(
                        "could not execute statement",
                        new RuntimeException("duplicate key value violates unique constraint \"ux_invitations_pending_customer_user\"")
                );

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(invitee.getEmail())).thenReturn(invitee);
                // no momento da checagem, ainda não existia convite pendente
                when(invitationRepository.existsByCustomerIdAndInvitedUserAccountIdAndInvitationStatus(administrator.getCustomerId(), invitee.getId(), InvitationStatus.PENDING)).thenReturn(false);
                when(invitationRepository.saveAndFlush(any(Invitation.class))).thenThrow(constraintViolation);

                DuplicatePendingInvitationException ex = assertThrows(DuplicatePendingInvitationException.class, () -> invitationService.sendInvitation(invitee.getEmail(), profileData));

                assertEquals("Já existe um convite pendente para este usuário", ex.getMessage());

                verify(invitationRepository, times(1)).saveAndFlush(any(Invitation.class));

                // sem salvar o convite, nenhum e-mail pode ser disparado
                verifyNoInteractions(eventPublisher, invitationResponseMapper);
            }

            @Test
            @DisplayName("deve usar a mesma mensagem quando a duplicidade vier da checagem ou da constraint do banco")
            void shouldUseSameMessageForPreCheckAndConstraintDuplicate() {
                UserAccount invitee = new UserAccount();
                invitee.setId(UUID.randomUUID());
                invitee.setEmail("convidado@gmail.com");
                invitee.setEmailVerified(true);
                invitee.setUserAccountType(UserAccountType.UNASSIGNED);

                DataIntegrityViolationException constraintViolation = new DataIntegrityViolationException(
                        "could not execute statement",
                        new RuntimeException("duplicate key value violates unique constraint \"ux_invitations_pending_customer_user\"")
                );

                when(customerTimeService.instant()).thenReturn(Instant.now());
                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(invitee.getEmail())).thenReturn(invitee);
                // 1ª chamada: barrada na checagem | 2ª chamada: passa na checagem e é barrada pela constraint
                when(invitationRepository.existsByCustomerIdAndInvitedUserAccountIdAndInvitationStatus(administrator.getCustomerId(), invitee.getId(), InvitationStatus.PENDING)).thenReturn(true, false);
                when(invitationRepository.saveAndFlush(any(Invitation.class))).thenThrow(constraintViolation);

                DuplicatePendingInvitationException preCheckEx = assertThrows(DuplicatePendingInvitationException.class, () -> invitationService.sendInvitation(invitee.getEmail(), profileData));

                // garante que a primeira exception veio da checagem, e não do banco
                verify(invitationRepository, never()).saveAndFlush(any(Invitation.class));

                DuplicatePendingInvitationException constraintEx = assertThrows(DuplicatePendingInvitationException.class, () -> invitationService.sendInvitation(invitee.getEmail(), profileData));

                verify(invitationRepository, times(1)).saveAndFlush(any(Invitation.class));

                assertEquals("Já existe um convite pendente para este usuário", preCheckEx.getMessage());
                assertEquals(preCheckEx.getMessage(), constraintEx.getMessage());

                verifyNoInteractions(eventPublisher, invitationResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando não for possível converter os dados do perfil para json")
            void shouldThrowIllegalStateExceptionWhenProfileDataSerializationFails() throws JsonProcessingException {
                UserAccount invitee = new UserAccount();
                invitee.setId(UUID.randomUUID());
                invitee.setEmail("convidado@gmail.com");
                invitee.setEmailVerified(true);
                invitee.setUserAccountType(UserAccountType.UNASSIGNED);

                JsonProcessingException serializationError = new JsonProcessingException("falha ao serializar") {};

                when(administratorRepository.findByEmail(adminEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.findUserByEmail(invitee.getEmail())).thenReturn(invitee);
                when(objectMapper.writeValueAsString(profileData)).thenThrow(serializationError);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> invitationService.sendInvitation(invitee.getEmail(), profileData));

                assertEquals("Falha ao serializar os dados do perfil do convite", ex.getMessage());

                assertSame(serializationError, ex.getCause());

                verify(invitationRepository, never()).saveAndFlush(any(Invitation.class));
                verifyNoInteractions(eventPublisher, invitationResponseMapper);
            }
        }
    }
    
    @Nested
    class expirePendingInvitations {

        @Test
        @DisplayName("deve passar ao job com o instant correto e devolver o count")
        void shouldDelegateWithCurrentInstantAndReturnCount() {
            Instant now = Instant.now();

            when(customerTimeService.instant()).thenReturn(now);
            when(invitationRepository.expirePendingInvitationsWithoutTenantFilter(now)).thenReturn(1);

            int result = invitationService.expirePendingInvitations();

            assertEquals(1, result);

            verify(customerTimeService, times(1)).instant();
            verify(invitationRepository, times(1)).expirePendingInvitationsWithoutTenantFilter(now);
        }
    }

    @Nested
    @DisplayName("testes dos métodos da entidade Invitation")
    class invitationEntityMethods {

        @Nested
        class isExpired {

            @Test
            @DisplayName("deve ser expirado, retornando true, quando o expiresAt armazenado for ANTES do que o atual momento")
            void shouldBeExpiredWhenExpiresAtIsBeforeNow() {
                Instant now = Instant.now();

                invitation.setExpiresAt(now.minus(1, ChronoUnit.DAYS));

                assertTrue(invitation.isExpired(now));
            }

            @Test
            @DisplayName("não deve ser expirado, retornando false, quando o expiresAt armazenado for IGUAL ao informado")
            void shouldNotBeExpiredWhenExpiresAtEqualsNow() {
                Instant now = Instant.now();

                invitation.setExpiresAt(now);

                assertFalse(invitation.isExpired(now));
            }

            @Test
            @DisplayName("não deve ser expirado, retornando false, quando o expiresAt armazenado for DEPOIS do que o atual momento")
            void shouldNotBeExpiredWhenExpiresAtIsAfterNow() {
                Instant now = Instant.now();

                invitation.setExpiresAt(now.plus(1, ChronoUnit.DAYS));

                assertFalse(invitation.isExpired(now));
            }
        }

        @Nested
        class isPending {

            @ParameterizedTest
            @EnumSource(InvitationStatus.class)
            void shouldBePendingOnlyWhenStatusIsPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                if (status == InvitationStatus.PENDING) {
                    assertTrue(invitation.isPending());
                } else {
                    assertFalse(invitation.isPending());
                }
            }
        }

        @Nested
        class accept {

            @Test
            @DisplayName("deve passar de PENDING para ACCEPTED e preencher o respondedAt")
            void shouldTransitionFromPendingAndSetRespondedAt() {
                Instant now = Instant.now();

                invitation.setInvitationStatus(InvitationStatus.PENDING);

                invitation.accept(now);

                assertEquals(InvitationStatus.ACCEPTED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
            @DisplayName("deve lançar exception e não alterar o convite quando o status não for PENDING")
            void shouldThrowInvitationNotPendingExceptionWhenStatusIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitation.accept(Instant.now()));

                assertEquals("Status precisa estar pendente para concluir a operação de accept.", ex.getMessage());

                assertEquals(status, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());
            }
        }

        @Nested
        class decline {

            @Test
            @DisplayName("deve passar de PENDING para DECLINED e preencher o respondedAt")
            void shouldTransitionFromPendingAndSetRespondedAt() {
                Instant now = Instant.now();

                invitation.setInvitationStatus(InvitationStatus.PENDING);

                invitation.decline(now);

                assertEquals(InvitationStatus.DECLINED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
            @DisplayName("deve lançar exception e não alterar o convite quando o status não for PENDING")
            void shouldThrowInvitationNotPendingExceptionWhenStatusIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitation.decline(Instant.now()));

                assertEquals("Status precisa estar pendente para concluir a operação de decline.", ex.getMessage());

                assertEquals(status, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());
            }
        }

        @Nested
        class revoke {

            @Test
            @DisplayName("deve passar de PENDING para REVOKED e preencher o respondedAt")
            void shouldTransitionFromPendingAndSetRespondedAt() {
                Instant now = Instant.now();

                invitation.setInvitationStatus(InvitationStatus.PENDING);

                invitation.revoke(now);

                assertEquals(InvitationStatus.REVOKED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
            @DisplayName("deve lançar exception e não alterar o convite quando o status não for PENDING")
            void shouldThrowInvitationNotPendingExceptionWhenStatusIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitation.revoke(Instant.now()));

                assertEquals("Status precisa estar pendente para concluir a operação de revoke.", ex.getMessage());

                assertEquals(status, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());
            }
        }

        @Nested
        class markExpired {

            @Test
            @DisplayName("deve passar de PENDING para EXPIRED e preencher o respondedAt")
            void shouldTransitionFromPendingAndSetRespondedAt() {
                Instant now = Instant.now();

                invitation.setInvitationStatus(InvitationStatus.PENDING);

                invitation.markExpired(now);

                assertEquals(InvitationStatus.EXPIRED, invitation.getInvitationStatus());
                assertEquals(now, invitation.getRespondedAt());
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
            @DisplayName("deve lançar exception e não alterar o convite quando o status não for PENDING")
            void shouldThrowInvitationNotPendingExceptionWhenStatusIsNotPending(InvitationStatus status) {
                invitation.setInvitationStatus(status);

                InvitationNotPendingException ex = assertThrows(InvitationNotPendingException.class, () -> invitation.markExpired(Instant.now()));

                assertEquals("Status precisa estar pendente para concluir a operação de markExpired.", ex.getMessage());

                assertEquals(status, invitation.getInvitationStatus());
                assertNull(invitation.getRespondedAt());
            }
        }
        
        @Nested
        class renew {

            @Test
            @DisplayName("deve renovar um convite PENDING, trocando o hash do token e a validade")
            void shouldRenewPendingInvitation() {
                Instant newExpiresAt = Instant.now().plus(10, ChronoUnit.DAYS);

                invitation.setInvitationStatus(InvitationStatus.PENDING);

                invitation.renew("new-token-hash", newExpiresAt);

                assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());
                assertEquals("new-token-hash", invitation.getVerificationTokenHash());
                assertEquals(newExpiresAt, invitation.getExpiresAt());
            }

            @Test
            @DisplayName("deve voltar um convite EXPIRED para PENDING, trocando o hash do token e a validade")
            void shouldRenewExpiredInvitationBackToPending() {
                Instant now = Instant.now();
                Instant newExpiresAt = now.plus(10, ChronoUnit.DAYS);

                invitation.setInvitationStatus(InvitationStatus.EXPIRED);
                invitation.setExpiresAt(now.minus(1, ChronoUnit.DAYS));

                invitation.renew("new-token-hash", newExpiresAt);

                assertEquals(InvitationStatus.PENDING, invitation.getInvitationStatus());
                assertEquals("new-token-hash", invitation.getVerificationTokenHash());
                assertEquals(newExpiresAt, invitation.getExpiresAt());

                // o convite volta a ser utilizável
                assertFalse(invitation.isExpired(now));
            }

            @Test
            @DisplayName("deve limpar o respondedAt ao renovar o convite")
            void shouldClearRespondedAtOnRenew() {
                Instant now = Instant.now();

                // o markExpired preenche o respondedAt
                invitation.markExpired(now);
                assertNotNull(invitation.getRespondedAt());

                invitation.renew("new-token-hash", now.plus(10, ChronoUnit.DAYS));

                assertNull(invitation.getRespondedAt());
            }

            @ParameterizedTest
            @EnumSource(value = InvitationStatus.class, names = {"PENDING", "EXPIRED"}, mode = EnumSource.Mode.EXCLUDE)
            @DisplayName("deve lançar exception e não alterar o convite quando o status não permitir a renovação")
            void shouldThrowInvalidInvitationProcessExceptionWhenStatusCannotBeRenewed(InvitationStatus status) {
                String originalTokenHash = invitation.getVerificationTokenHash();
                Instant originalExpiresAt = invitation.getExpiresAt();

                invitation.setInvitationStatus(status);

                InvalidInvitationProcessException ex = assertThrows(InvalidInvitationProcessException.class, () -> invitation.renew("new-token-hash", Instant.now().plus(10, ChronoUnit.DAYS)));

                assertEquals("Status precisa obrigatoriamente ser pending ou expired para a operação de renew", ex.getMessage());

                assertEquals(status, invitation.getInvitationStatus());
                assertEquals(originalTokenHash, invitation.getVerificationTokenHash());
                assertEquals(originalExpiresAt, invitation.getExpiresAt());
            }
        }
    }
}
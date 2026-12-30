package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.exceptions.EntityLimitExceededException;
import com.travel_system.backend_app.exceptions.InactiveAccountModificationException;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.AdministratorRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.AdministratorResponseMapper;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Administrator;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.dtos.request.AddressUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.AdministratorUpdateDTO;
import com.travel_system.backend_app.model.enums.CitySize;
import com.travel_system.backend_app.model.enums.ClientSector;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.admin.AdministratorProfileDTO;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.response.AddressResponseDTO;
import com.travel_system.backend_app.model.dtos.response.AdministratorResponseDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.AdministratorRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.resolvers.AuthenticatedUserResolver;
import io.grpc.xds.shaded.io.envoyproxy.envoy.config.bootstrap.v3.Admin;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.runners.ParentRunner;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.shaded.com.google.common.primitives.ImmutableIntArray;
import org.testcontainers.shaded.org.checkerframework.checker.units.qual.A;

import java.security.Security;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;

import static com.travel_system.backend_app.infrastructure.TenantContext.setCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdministratorServiceTest {

    @BeforeEach
    void setUp() {
        UUID customerId = UUID.randomUUID();

        // usuário logado
        Authentication auth = new UsernamePasswordAuthenticationToken(
                "admin@email.com", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(auth);

        // seta customerId
        TenantContext.setCurrentTenant(customerId);

        adminId = UUID.randomUUID();

        userAccount = new UserAccount(
                UUID.randomUUID(),
                "admin@email.com",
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
                adminId,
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

        City city = new City(
                LocalDate.now().minusDays(100),
                LocalDate.now().minusDays(365),
                GeneralStatus.ACTIVE,
                CitySize.CITY,
                "Feira de Santana",
                UUID.randomUUID()
        );

        Address customerAddress = new Address(
                UUID.randomUUID(),
                "Avenida Getúlio Vargas",
                1500,
                "Centro",
                "Feira de Santana",
                "44001-525",
                "Sala 301"
        );

        customer = new Customer(
                customerId,
                "Coração de Maria",
                "coracao-de-maria",
                "Coração de Maria SDASDFDF",
                "11222333000181",
                "contato@coracaodemaria.com",
                "75936251234",
                GeneralStatus.ACTIVE,
                city,
                ClientSector.PUBLIC_CLIENT,
                null,
                customerAddress,
                null,
                null,
                false,
                true,
                LocalDate.now().minusDays(60),
                30,
                30,
                7,
                CustomerPlan.LITE,
                Set.of(Shift.MORNING, Shift.AFTERNOON),
                Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                "America/Sao_Paulo",
                true,
                Instant.now().minus(365, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS)
        );

        administratorResponseDTO = new AdministratorResponseDTO(adminId, "admin@email.com", "Admin", "Exemplo", "+5575903827183", null, null, "03/09/2003", "Secretário Geral", GeneralStatus.ACTIVE, LocalDateTime.now().minusDays(10), null, getCurrentTenant());

        admEmail = administrator.getUserAccount().getEmail();
    }

    @AfterEach
    void tearDown() {
        TenantContext.removeCurrentTenant();
        SecurityContextHolder.clearContext();
    }

    @InjectMocks
    private AdministratorService administratorService;

    @Mock
    private AdministratorRepository administratorRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private AdministratorRequestMapper admRequestMapper;
    @Mock
    private AdministratorResponseMapper admResponseMapper;

    @Mock
    private UserAccountService userAccountService;
    @Mock
    private PasswordEncoder passwordEncoder;

    AdministratorResponseDTO administratorResponseDTO;
    Administrator administrator;
    UserAccount userAccount;
    Customer customer;

    String admEmail;
    UUID adminId;

    @Nested
    class getAllAdministrators {

        @Test
        @DisplayName("Deve retornar corretamente os administradores mapeados, via page, com tenant setado corretamente")
        void shouldReturnMappedAdministratorsPageWhenTenantIsSet() {
            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(
                    List.of(administrator),
                    pageable,
                    21
            );
            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(pageMock);

            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    null, null, null, null, null, pageable
            );

            assertNotNull(result);
            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().get(0));

            assertEquals(21, result.getTotalElements());
            assertEquals(2, result.getTotalPages());
            assertEquals(15, result.getSize());
            assertEquals(0, result.getNumber());
            assertTrue(result.isFirst());
            assertFalse(result.isLast());

            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            verify(admResponseMapper).toDTO(administrator);
        }

        @Test
        @DisplayName("Deve aplicar a normalização do EMAIL corretamente antes da execução de qualquer querie")
        void shouldLowercaseEmailBeforeQuerying() {
            String email = "JohnTextor@gmail.COM";

            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(
                    List.of(administrator),
                    pageable,
                    21
            );
            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(pageMock);

            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    email, null, null, null, null, pageable
            );

            // o repositório deve receber o email já normalizado em minúsculas
            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    eq("johntextor@gmail.com"),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().getFirst());
        }

        @Test
        @DisplayName("Deve aplicar a conversão dos campos BLANK para null")
        void shouldConvertBlankFiltersToNull() {
            String blankEmail = " ";

            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(
                    List.of(administrator),
                    pageable,
                    21
            );
            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(pageMock);

            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    blankEmail, null, null, null, null, pageable
            );

            // o repositório deve receber o email já normalizado em minúsculas
            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    eq(null),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().getFirst());
        }

        @Test
        @DisplayName("Deve aplicar a limpeza via trim corretamente em strings")
        void shouldTrimFilterValues() {
            String email = " Texttor@gmail.com ";

            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(
                    List.of(administrator),
                    pageable,
                    21
            );
            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(pageMock);

            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    email, null, null, null, null, pageable
            );

            // o repositório deve receber o email já normalizado em minúsculas
            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    eq("texttor@gmail.com"),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().getFirst());
        }

        @Test
        @DisplayName("Deve passar null para os filtros quando eles não forem informados")
        void shouldPassNullFiltersWhenNoFiltersAreProvided() {
            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(
                    List.of(administrator),
                    pageable,
                    21
            );
            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(pageMock);

            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    null, null, null, null, null, pageable
            );

            // sem filtros informados, todos devem chegar como null no repositório
            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().getFirst());
        }

        @Test
        @DisplayName("Deve ignorar o sort e manter a página e o tamanho")
        void shouldIgnoreSortAndKeepPageNumberAndSize() {
            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(
                    List.of(administrator),
                    pageable,
                    21
            );
            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(pageMock);

            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    null, null, null, null, null, pageable
            );

            ArgumentCaptor<Pageable> pageableArgumentCaptor = ArgumentCaptor.forClass(Pageable.class);

            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    pageableArgumentCaptor.capture()
            );

            Pageable captorValue = pageableArgumentCaptor.getValue();

            assertTrue(captorValue.getSort().isUnsorted());
            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().getFirst());

        }

        @Test
        @DisplayName("Deve retornar uma Page vazia quando não houver match correspondentes")
        void shouldReturnEmptyPageWhenNoAdministratorsMatch() {
            Pageable pageable = PageRequest.of(0, 15);

            when(administratorRepository.findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            )).thenReturn(Page.empty());

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministrators(
                    null, null, null, null, null, pageable
            );

            verify(administratorRepository).findAllByOptionalFilters(
                    eq(getCurrentTenant()),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    isNull(),
                    eq(pageable)
            );

            assertEquals(0, result.getContent().size());

            verify(admResponseMapper, never()).toDTO(any());
        }

        // ERROR CASE

        @Test
        @DisplayName("Deve lançar exception quando o customerId da LocalThread for null")
        void shouldThrowIllegalStateExceptionWhenTenantIsNull() {
            setCurrentTenant(null);

            Pageable pageable = PageRequest.of(0, 15);

            assertThrows(IllegalStateException.class, () -> administratorService.getAllAdministrators(null, null, null, null, null, pageable));

            verifyNoMoreInteractions(administratorRepository);
            verify(admResponseMapper, never()).toDTO(any());
            verify(admRequestMapper, never()).toEntity(any());
        }
    }

    @Nested
    class getAllAdministratorsByStatus {

        @Test
        @DisplayName("deve retornar os adms cujo status corresponde")
        void shouldReturnAdministratorsWithGivenStatus() {
            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(List.of(administrator), pageable, 21);

            when(administratorRepository.findByStatus(GeneralStatus.ACTIVE, pageable)).thenReturn(pageMock);
            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministratorsByStatus(GeneralStatus.ACTIVE, pageable);

            assertNotNull(result);
            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().get(0));

            assertEquals(21, result.getTotalElements());
            assertEquals(2, result.getTotalPages());
            assertEquals(15, result.getSize());
            assertEquals(0, result.getNumber());
            assertTrue(result.isFirst());
            assertFalse(result.isLast());

            verify(administratorRepository, times(1)).findByStatus(any(), any());
            verify(admResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("Deve passar por padrão ativo no status quando o parâmetro for nulo")
        void shouldDefaultToActiveStatusWhenStatusIsNull() {
            Pageable pageable = PageRequest.of(0, 15);
            PageImpl<Administrator> pageMock = new PageImpl<>(List.of(administrator), pageable, 21);

            when(administratorRepository.findByStatus(GeneralStatus.ACTIVE, pageable)).thenReturn(pageMock);
            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministratorsByStatus(null, pageable);

            assertNotNull(result);
            assertEquals(1, result.getContent().size());
            assertEquals(administratorResponseDTO, result.getContent().get(0));

            assertEquals(21, result.getTotalElements());
            assertEquals(2, result.getTotalPages());
            assertEquals(15, result.getSize());
            assertEquals(0, result.getNumber());
            assertTrue(result.isFirst());
            assertFalse(result.isLast());

            verify(administratorRepository, times(1)).findByStatus(any(), any());
            verify(admResponseMapper, times(1)).toDTO(any());
        }

        @Test
        @DisplayName("Deve retornar uma empty page quando não encontrar administradores correspondentes")
        void shouldReturnEmptyPageWhenNoAdministratorsFound() {
            Pageable pageable = PageRequest.of(0, 15);

            when(administratorRepository.findByStatus(GeneralStatus.INACTIVE, pageable)).thenReturn(Page.empty());

            Page<AdministratorResponseDTO> result = administratorService.getAllAdministratorsByStatus(GeneralStatus.INACTIVE, pageable);

            assertTrue(result.getContent().isEmpty());

            assertNotNull(result);
            assertEquals(0, result.getContent().size());

            verifyNoMoreInteractions(administratorRepository);
            verify(admResponseMapper, never()).toDTO(any());
        }
    }

    @Nested
    class getCurrentAdministrator {

        @Test
        @DisplayName("Deve retornar o administrador atual quando ele está autenticado")
        void shouldReturnCurrentAdministratorWhenAuthenticated() {
            when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
            when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

            AdministratorResponseDTO result = administratorService.getCurrentAdministrator();

            assertNotNull(result);

            assertEquals(result.email(), admEmail);
            assertEquals(result.id(), administrator.getId());

            verify(administratorRepository, times(1)).findByEmail(any());
            verify(admResponseMapper, times(1)).toDTO(any());
        }
        
        // ERROR CASES

        @Test
        @DisplayName("deve lançar 404 quando o administrador não for encontrado pelo email")
        void shouldThrowEntityNotFoundExceptionWhenAdministratorNotFoundForEmail() {
            when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.empty());

            EntityNotFoundException msg = assertThrows(EntityNotFoundException.class, () -> administratorService.getCurrentAdministrator());

            assertEquals("Administrador não encontrado para o email: " + admEmail, msg.getMessage());

            verifyNoMoreInteractions(administratorRepository);
            verify(admResponseMapper, never()).toDTO(any());
        }

        @Test
        @DisplayName("Deve propagar a exception AccessDenied quando o administador não estiver autenticado")
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated()   {
            // desfaz a autenticação
            SecurityContextHolder.getContext().setAuthentication(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> administratorService.getCurrentAdministrator());

            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(administratorRepository, admResponseMapper);
        }
    }

    @Nested
    class createForExistingAccount {
        AdministratorProfileDTO profileDTO;

        @BeforeEach
        void setUp() {
            AdministratorInvitationDTO invitationDTO = new AdministratorInvitationDTO(
                    "Coordenadora"
            );

            AddressRequestDTO addressRequestDTO = new AddressRequestDTO(
                    "Rua das Acácias",
                    250,
                    "Centro",
                    "Feira de Santana",
                    "44001000",
                    "Casa 02"
            );

            AdministratorAcceptDTO acceptDTO = new AdministratorAcceptDTO(
                    "Maria",
                    "Oliveira",
                    "52998224725",
                    LocalDate.of(1995, 4, 12),
                    "75991234567",
                    addressRequestDTO
            );

            profileDTO = new AdministratorProfileDTO(invitationDTO, acceptDTO);
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("Deve realizar a criação do administrador quando os dados são válidos e o limite (de admins) está dentro do permitido")
            void shouldCreateAdministratorWhenDataIsValidAndBelowLimit() {
                when(admRequestMapper.toEntity(profileDTO)).thenReturn(administrator);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(administratorRepository.save(administrator)).thenReturn(administrator);

                Administrator result = administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                assertEquals(administrator.getId(), result.getId());
                assertEquals(administrator.getTelephone(), result.getTelephone());
                assertEquals(administrator.getCpf(), result.getCpf());
                assertEquals(administrator.getCustomerId(), result.getCustomerId());
                assertEquals(administrator.getStatus(), result.getStatus());
                assertEquals(administrator.getUserAccount().getId(), result.getUserAccount().getId());

                verify(administratorRepository, times(1)).save(any());
                verify(admRequestMapper, times(1)).toEntity(any());
            }

            @Test
            @DisplayName("deve realizar o check de duplicidade do telefone e normalizar o número antes de salvar")
            void shouldCheckTelephoneDuplicityUsingNormalizedNumberBeforeSaving() {
                /*
                * o dto já cntém o número não normalizado. O when da verificação é, por padrão, false quando não informado
                * apenas declarando para deixar explicíto
                * */

                when(administratorRepository.existsByTelephoneIgnoringTenant(profileDTO.administratorAccept().telephone()))
                        .thenReturn(false);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                when(admRequestMapper.toEntity(profileDTO)).thenReturn(administrator);
                when(administratorRepository.save(administrator)).thenReturn(administrator);

                Administrator result = administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                assertEquals(administrator.getId(), result.getId());

                assertEquals("+5575991234567", result.getTelephone());

                verify(administratorRepository, times(1)).save(any());

                verify(admRequestMapper, times(1)).toEntity(any());
            }

            @Test
            @DisplayName("deve criar o adm quando o limite é apenas UM de diferença (limit - 1)")
            void shouldCreateAdministratorWhenCountIsOneBelowLimit() {
                // verificar o plano declarado, fazendo por padrão no lite
                when(administratorRepository.countAdministratorsInThisCustomer(getCurrentTenant()))
                        .thenReturn(1);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(admRequestMapper.toEntity(profileDTO)).thenReturn(administrator);
                when(administratorRepository.save(administrator)).thenReturn(administrator);

                Administrator result = administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                assertEquals(administrator.getId(), result.getId());;

                verify(administratorRepository, times(1)).save(any());
                verify(admRequestMapper, times(1)).toEntity(any());
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando a conta já existir no sistema")
            void shouldThrowDuplicateResourceExceptionWhenUserAccountAlreadyHasAdministrator() {
                when(administratorRepository.existsByUserAccountIdIgnoringTenant(userAccount.getId())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("Esse usuário já existe no sistema", ex.getMessage());

                verify(admRequestMapper, never()).toEntity(any());
                verify(administratorRepository, never()).save(any());

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o telefone já existir no sistema")
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyExists() {
                when(administratorRepository.existsByTelephoneIgnoringTenant(profileDTO.administratorAccept().telephone()))
                        .thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("Já existe um usuário com esse telefone no sistema", ex.getMessage());

                verify(admRequestMapper, never()).toEntity(any());
                verify(administratorRepository, never()).save(any());

                verify(administratorRepository, times(1)).existsByUserAccountIdIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByTelephoneIgnoringTenant(any());

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o cpf já existir no sistema")
            void shouldThrowDuplicateResourceExceptionWhenCpfAlreadyExists() {
                when(administratorRepository.existsByCpfIgnoringTenant(profileDTO.administratorAccept().cpf()))
                        .thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("Já existe um usuário com esse cpf no sistema", ex.getMessage());

                verify(admRequestMapper, never()).toEntity(any());
                verify(administratorRepository, never()).save(any());

                verify(administratorRepository, times(1)).existsByUserAccountIdIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByTelephoneIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByCpfIgnoringTenant(any());

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o limite de cadastros de novos ADM chegar (count == limit). Testa apenas a igualdade")
            void shouldThrowEntityLimitExceededExceptionWhenLimitIsReached() {
                when(administratorRepository.countAdministratorsInThisCustomer(getCurrentTenant()))
                        .thenReturn(2);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals(
                        "Limite de cadastro de Administradores no seu plano atingido. Para mais cadastros faça um upgrade ou personalize seu plano.",
                        ex.getMessage()
                );

                verify(admRequestMapper, never()).toEntity(any());
                verify(administratorRepository, never()).save(any());

                verify(administratorRepository, times(1)).existsByUserAccountIdIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByTelephoneIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByCpfIgnoringTenant(any());
                verify(administratorRepository, times(1)).countAdministratorsInThisCustomer(any());

                verify(customerRepository, times(1)).findById(any());

                verifyNoMoreInteractions(administratorRepository, customerRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o limite de cadastros de novos ADM já estiver excedido (count > limit)")
            void shouldThrowEntityLimitExceededExceptionWhenCountExceedsLimit() {
                when(administratorRepository.countAdministratorsInThisCustomer(getCurrentTenant()))
                        .thenReturn(3);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals(
                        "Limite de cadastro de Administradores no seu plano atingido. Para mais cadastros faça um upgrade ou personalize seu plano.",
                        ex.getMessage()
                );

                verify(admRequestMapper, never()).toEntity(any());
                verify(administratorRepository, never()).save(any());

                verify(administratorRepository, times(1)).existsByUserAccountIdIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByTelephoneIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByCpfIgnoringTenant(any());
                verify(administratorRepository, times(1)).countAdministratorsInThisCustomer(any());

                verify(customerRepository, times(1)).findById(any());

                verifyNoMoreInteractions(administratorRepository, customerRepository);

            }

            @Test
            @DisplayName("deve lançar exception quando o customer não for encontrado na consulta")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(administratorRepository.countAdministratorsInThisCustomer(getCurrentTenant()))
                        .thenReturn(1);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals(
                        "Customer não encontrado",
                        ex.getMessage()
                );

                verify(admRequestMapper, never()).toEntity(any());
                verify(administratorRepository, never()).save(any());

                verify(administratorRepository, times(1)).existsByUserAccountIdIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByTelephoneIgnoringTenant(any());
                verify(administratorRepository, times(1)).existsByCpfIgnoringTenant(any());
                verify(administratorRepository, times(1)).countAdministratorsInThisCustomer(any());

                verify(customerRepository, times(1)).findById(any());

                verifyNoMoreInteractions(administratorRepository, customerRepository);
            }

            @Test
            @DisplayName("deve buscar o customer apenas uma vez se o limite for execido")
            void shouldFetchCustomerOnlyOnceWhenLimitIsExceeded() {
                when(administratorRepository.countAdministratorsInThisCustomer(getCurrentTenant()))
                        .thenReturn(3);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                assertThrows(EntityLimitExceededException.class,
                        () -> administratorService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                verify(customerRepository, times(1)).findById(eq(getCurrentTenant()));

                verifyNoMoreInteractions(customerRepository);
            }
        }
    }

    @Nested
    class updateCurrentAdministrator {
        AdministratorUpdateDTO updateDTO;

        @BeforeEach
        void setUp() {
            AddressUpdateDTO addressUpdateDTO = new AddressUpdateDTO(
                    "Rua Sergipe",
                    87,
                    "Kalilândia",
                    "Feira de Santana",
                    "44025180",
                    "Bloco B"
            );

            updateDTO = new AdministratorUpdateDTO(
                    "novo.admin@email.com",
                    "NovaSenha@123",
                    "Carlos",
                    "Santana",
                    "75988776655",
                    "Gerente Operacional",
                    LocalDate.of(1990, 7, 25),
                    addressUpdateDTO
            );
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve realizar o update do admin quando os dados são válidos")
            void shouldUpdateAdministratorWhenDataIsValid() {
                String encodedPassword = "shdasd=12das2-sdyas";

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(passwordEncoder.encode(updateDTO.password())).thenReturn(encodedPassword);
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                // campos que o próprio service altera
                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                assertEquals(updateDTO.email(), saved.getUserAccount().getEmail());

                assertEquals("+55" + updateDTO.telephone(), saved.getTelephone());

                // demais campos são responsabilidade do MapStruct
                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verify(userAccountService, times(1)).changePassword(userAccount, encodedPassword);
                verify(passwordEncoder, times(1)).encode(updateDTO.password());
            }

            @Test
            @DisplayName("deve atualizar o email quando o novo email não existe no sistema")
            void shouldUpdateEmailWhenNewEmailIsNotRegistered() {
                updateDTO = new AdministratorUpdateDTO("novo.admin@email.com", null, null, null, null, null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                // campos que o próprio service altera
                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                assertEquals(updateDTO.email(), saved.getUserAccount().getEmail());

                // demais campos não devem ter sido alterados
                assertEquals("$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk", administrator.getUserAccount().getPassword());
                assertEquals("+5575903827183", administrator.getTelephone());

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verifyNoInteractions(passwordEncoder);
            }

            @Test
            @DisplayName("não deve chamar o if de verificação de duplicidade de email caso o novo email que vem do dto seja igual ao email atual")
            void shouldNotCheckEmailDuplicityWhenEmailIsSameAsCurrent() {
                updateDTO = new AdministratorUpdateDTO("admin@email.com", null, null, null, null, null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);
                
                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                assertEquals(updateDTO.email(), saved.getUserAccount().getEmail());

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verify(userAccountRepository, never()).existsByEmail(any());

                verifyNoInteractions(passwordEncoder);
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("deve manter o email atual caso o campo com o novo email venha null ou vazio")
            void shouldKeepCurrentEmailWhenEmailIsNullOrBlank(String email) {
                updateDTO = new AdministratorUpdateDTO(email, null, null, null, null, null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                assertEquals("admin@email.com", saved.getUserAccount().getEmail());

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verifyNoInteractions(passwordEncoder);
            }

            @Test
            @DisplayName("deve realizar o encoding e atualização da senha quando for inserida")
            void shouldEncodeAndUpdatePasswordWhenPasswordIsProvided() {
                String encodedPassword = "shdasd=12das2-sdyas";

                updateDTO = new AdministratorUpdateDTO(null, "new_account_password_26", null, null, null, null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(passwordEncoder.encode(updateDTO.password())).thenReturn(encodedPassword);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verify(userAccountService, times(1)).changePassword(userAccount, encodedPassword);
                verify(passwordEncoder, times(1)).encode(any());
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("não deve realizar o encoding ou atualização da senha quando o campo destinado for null ou vazio")
            void shouldNotChangePasswordWhenPasswordIsNullOrBlank(String password) {
                updateDTO = new AdministratorUpdateDTO(null, password, null, null, null, null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                // verifica se a senha continua a mesma
                assertEquals("$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk", saved.getUserAccount().getPassword());

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verifyNoInteractions(passwordEncoder);
            }

            @Test
            @DisplayName("não deve chamar o if de verificação de duplicidade de telefone caso o telefone informado seja o igual ao telefone atual")
            void shouldNotCheckTelephoneDuplicityWhenNormalizedTelephoneIsSameAsCurrent() {
                updateDTO = new AdministratorUpdateDTO(null, null, null, null, "(75) 9 03827183", null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                // telefone continua igual, mas normalizado
                assertEquals("+5575903827183", saved.getTelephone());

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verify(administratorRepository, never()).existsByTelephoneIgnoringTenant(any());

                verifyNoInteractions(passwordEncoder);
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("deve manter o telefone atual caso o campo com o novo telefone venha null ou vazio")
            void shouldSkipTelephoneValidationWhenTelephoneIsNullOrBlank(String telephone) {
                updateDTO = new AdministratorUpdateDTO(null, null, null, null, telephone, null, null, null);

                ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.save(administrator)).thenReturn(administrator);
                when(admResponseMapper.toDTO(administrator)).thenReturn(administratorResponseDTO);

                AdministratorResponseDTO result = administratorService.updateCurrentAdministrator(updateDTO);

                assertSame(administratorResponseDTO, result);

                verify(administratorRepository, times(1)).save(admArgCaptor.capture());
                Administrator saved = admArgCaptor.getValue();

                assertEquals("+5575903827183", saved.getTelephone());

                verify(admRequestMapper, times(1)).administratorUpdateFromDTO(updateDTO, administrator);
                verify(admResponseMapper, times(1)).toDTO(administrator);

                verify(administratorRepository, never()).existsByTelephoneIgnoringTenant(any());

                verifyNoInteractions(passwordEncoder);

            }
        }
        
        @Nested
        class failureCases {

            @Test
            @DisplayName("deve propagar a exception de acesso negado caso o user não esteja autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                // remove a autenticação
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> administratorService.updateCurrentAdministrator(updateDTO));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(administratorRepository, userAccountRepository, passwordEncoder, admRequestMapper, admResponseMapper );
            }

            @Test
            @DisplayName("deve lançar not found quando o administrador não for encontrado")
            void shouldThrowEntityNotFoundExceptionWhenAdministratorNotFound() {
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> administratorService.updateCurrentAdministrator(updateDTO));

                assertEquals("Administrador não encontrado para o email: " + admEmail, ex.getMessage());

                verifyNoInteractions(userAccountRepository, passwordEncoder, admRequestMapper, admResponseMapper );

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar bad request quando a conta estiver inativa")
            void shouldThrowInactiveAccountModificationExceptionWhenAccountIsInactive() {
                administrator.setStatus(GeneralStatus.INACTIVE);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));

                InactiveAccountModificationException ex = assertThrows(InactiveAccountModificationException.class, () -> administratorService.updateCurrentAdministrator(updateDTO));

                assertEquals("Não é possível atualizar uma conta desativada", ex.getMessage());

                verifyNoInteractions(userAccountRepository, passwordEncoder, admRequestMapper, admResponseMapper );

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar bad request quando o novo email já estiver registrado no sistema")
            void shouldThrowDuplicateResourceExceptionWhenEmailAlreadyRegistered() {
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(userAccountRepository.existsByEmail("novo.admin@email.com")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> administratorService.updateCurrentAdministrator(updateDTO));

                assertEquals("Email já registrado no sistema", ex.getMessage());

                verify(administratorRepository, times(1)).findByEmail(any());
                verify(userAccountRepository, times(1)).existsByEmail(any());

                verifyNoMoreInteractions(administratorRepository, userAccountRepository);

                verifyNoInteractions(passwordEncoder, admRequestMapper, admResponseMapper );
            }

            @Test
            @DisplayName("deve lançar bad request quando o novo telefone já existir no sistema")
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyRegistered() {
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.existsByTelephoneIgnoringTenant("+5575988776655")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> administratorService.updateCurrentAdministrator(updateDTO));

                assertEquals("Telefone já registrado no sistema", ex.getMessage());

                verify(administratorRepository, times(1)).findByEmail(any());
                verify(administratorRepository, times(1)).existsByTelephoneIgnoringTenant(any());

                verifyNoMoreInteractions(administratorRepository);

                verifyNoInteractions(passwordEncoder, admRequestMapper, admResponseMapper );
            }
        }
    }

    @Nested
    class updateAdministrator {
        @BeforeEach
        void setUp() {
            verifyNoInteractions(customerRepository, userAccountRepository, admRequestMapper, admResponseMapper);
        }

        @Test
        @DisplayName("deve realizar a desativação do admininstrador corretamente quando ele existir")
        void shouldDeactivateAdministratorWhenOtherActiveAdministratorsExist() {
            when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
            when(administratorRepository.countActiveAdministrators(GeneralStatus.ACTIVE)).thenReturn(2);
            when(administratorRepository.save(administrator)).thenReturn(administrator);

            administratorService.updateAdministrator(GeneralStatus.INACTIVE);

            ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

            verify(administratorRepository, times(1)).save(admArgCaptor.capture());

            Administrator argCaptorValue = admArgCaptor.getValue();

            assertSame(GeneralStatus.INACTIVE, argCaptorValue.getStatus());

            verifyNoMoreInteractions(administratorRepository);
        }

        @Test
        @DisplayName("deve ativar o administrador atualmente inativo com sucesso")
        void shouldActivateAdministratorWhenCurrentlyInactive() {
            administrator.setStatus(GeneralStatus.INACTIVE);

            when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
            when(administratorRepository.save(administrator)).thenReturn(administrator);

            administratorService.updateAdministrator(GeneralStatus.ACTIVE);

            ArgumentCaptor<Administrator> admArgCaptor = ArgumentCaptor.forClass(Administrator.class);

            verify(administratorRepository, times(1)).save(admArgCaptor.capture());
            Administrator argCaptorValue = admArgCaptor.getValue();

            assertSame(GeneralStatus.ACTIVE, argCaptorValue.getStatus());

            verify(administratorRepository, never()).countActiveAdministrators(any());

            verifyNoMoreInteractions(administratorRepository);
        }

        @Nested
        class failureCases {

            @ParameterizedTest
            @EnumSource(GeneralStatus.class)
            @DisplayName("deve lançar bad request quando o status informado for igual ao atual")
            void shouldThrowDuplicateResourceExceptionWhenStatusIsAlreadyTheSame(GeneralStatus newStatus) {
                administrator.setStatus(newStatus);

                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> administratorService.updateAdministrator(newStatus));

                assertEquals("Administrador já está com status, " + newStatus, ex.getMessage());

                // status devem ser os mesmos
                assertSame(newStatus, administrator.getStatus());

                verify(administratorRepository, never()).countActiveAdministrators(any());
                verify(administratorRepository, never()).save(any());

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar bad request quando a requisição de desativação partir do último administrador ativo do customer")
            void shouldThrowIllegalStateExceptionWhenDeactivatingLastActiveAdministrator() {
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
                when(administratorRepository.countActiveAdministrators(GeneralStatus.ACTIVE)).thenReturn(1);

                IllegalStateException exception = assertThrows(IllegalStateException.class, () -> administratorService.updateAdministrator(GeneralStatus.INACTIVE));

                assertEquals("Não é possível desativar o último administrador ativo do sistema.", exception.getMessage());

                verify(administratorRepository, times(1)).countActiveAdministrators(any());
                verify(administratorRepository, never()).save(any());

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve lançar not found quando o administrador não for encontrado")
            void shouldThrowEntityNotFoundExceptionWhenAdministratorNotFound() {
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> administratorService.updateAdministrator(GeneralStatus.ACTIVE));

                assertEquals("Administrador não encontrado para o email: " + admEmail, ex.getMessage());

                verifyNoMoreInteractions(administratorRepository);
            }

            @Test
            @DisplayName("deve propapagar a exception de acesso negado quando o user não estiver autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                // remove a autenticação
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> administratorService.updateAdministrator(GeneralStatus.ACTIVE));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(administratorRepository);
            }
        }
    }
}
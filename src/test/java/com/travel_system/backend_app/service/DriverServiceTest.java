package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.CnhRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.DriverRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.DriverResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverAcceptDTO;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverInvitationDTO;
import com.travel_system.backend_app.model.dtos.invitation.driver.DriverProfileDTO;
import com.travel_system.backend_app.model.dtos.request.*;
import com.travel_system.backend_app.model.dtos.response.AddressResponseDTO;
import com.travel_system.backend_app.model.dtos.response.CnhResponseDTO;
import com.travel_system.backend_app.model.dtos.response.DriverCnhExpirationDTO;
import com.travel_system.backend_app.model.dtos.response.DriverResponseDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.*;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cglib.core.Local;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static com.travel_system.backend_app.infrastructure.TenantContext.setCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverServiceTest {

    @BeforeEach
    void setUp() {
        UUID customerId = UUID.randomUUID();
        driverEmail = "driver@gmail.com";

        // autenticação
        Authentication auth = new UsernamePasswordAuthenticationToken(driverEmail, null, List.of(new SimpleGrantedAuthority("ROLE_DRIVER")));

        SecurityContextHolder.getContext().setAuthentication(auth);

        // seta customerId
        TenantContext.setCurrentTenant(customerId);

        userAccount = new UserAccount(
                UUID.randomUUID(),
                driverEmail,
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.DRIVER,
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
                "Avenida Getúlio Vargas",
                1250,
                "Centro",
                "Feira de Santana",
                "44001-525",
                "Apto 302"
        );

        cnh = new Cnh(
                UUID.randomUUID(),
                "04512378960",
                new HashSet<>(Set.of(CnhCategory.CATEGORY_B, CnhCategory.CATEGORY_D)),
                null,
                LocalDate.now().plusYears(3),
                LocalDate.of(2010, 5, 14),
                Instant.now().minus(20, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS)
        );
        cnh.assignCustomer(customerId);

        // entidade
        driver = new Driver(
                UUID.randomUUID(),
                userAccount,
                "Carlos",
                "Souza",
                "+5575998877665",
                "52998224725",
                address,
                cnh,
                null,
                LocalDate.of(1985, 7, 22),
                GeneralStatus.ACTIVE,
                "Feira de Santana",
                0,
                LocalDateTime.now().minusDays(20),
                LocalDateTime.now().minusDays(1),
                null
        );
        driver.setDriverShifts(new HashSet<>(Set.of(Shift.MORNING, Shift.AFTERNOON)));
        driver.assignCustomer(customerId);

        cnh.setDriver(driver);

        City city = new City(
                LocalDate.now().minusDays(60),
                LocalDate.now().minusDays(60),
                GeneralStatus.ACTIVE,
                CitySize.CITY,
                "Feira de Santana",
                UUID.randomUUID()
        );

        Address customerAddress = new Address(
                UUID.randomUUID(),
                "Avenida Transnordestina",
                3000,
                "Novo Horizonte",
                "Feira de Santana",
                "44036-900",
                "Bloco A"
        );

        // customer do tenant atual
        customer = new Customer(
                customerId,
                "TransUni Feira",
                "transuni-feira",
                "TransUni Transportes Universitários LTDA",
                "11222333000181",
                "contato@transuni.com.br",
                "+557532214455",
                GeneralStatus.ACTIVE,
                city,
                ClientSector.PRIVATE_CLIENT,
                "https://cdn.exemplo.com/customers/transuni-feira.png",
                customerAddress,
                null,
                null,
                false,
                true,
                LocalDate.now().minusDays(60),
                30,
                30,
                7,
                CustomerPlan.PRO,
                new HashSet<>(Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT)),
                new HashSet<>(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)),
                "America/Bahia",
                true,
                Instant.now().minus(60, ChronoUnit.DAYS),
                Instant.now().minus(2, ChronoUnit.DAYS)
        );


        // dtos auxiliares
        AddressResponseDTO addressResponseDTO = new AddressResponseDTO(
                address.getId(),
                "Avenida Getúlio Vargas",
                1250,
                "Centro",
                "Feira de Santana",
                "44001-525",
                "Apto 302"
        );

        CnhResponseDTO cnhResponseDTO = new CnhResponseDTO(
                cnh.getId(),
                "04512378960",
                Set.of(CnhCategory.CATEGORY_B, CnhCategory.CATEGORY_D),
                cnh.getCnhExpirationDate(),
                LocalDate.of(2010, 5, 14),
                cnh.getCreatedAt(),
                cnh.getUpdatedAt()
        );

        driverResponseDTO = new DriverResponseDTO(
                driver.getId(),
                "Carlos",
                "Souza",
                driverEmail,
                "+5575998877665",
                null,
                "52998224725",
                addressResponseDTO,
                cnhResponseDTO,
                "Feira de Santana",
                0,
                customerId,
                driver.getCreatedAt(),
                GeneralStatus.ACTIVE
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.removeCurrentTenant();
    }

    @InjectMocks
    private DriverService driverService;

    @Mock
    private DriverRepository driverRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private TravelRepository travelRepository;

    @Mock
    private CnhService cnhService;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private UserAccountService userAccountService;

    @Mock
    private DriverResponseMapper driverResponseMapper;
    @Mock
    private DriverRequestMapper driverRequestMapper;

    private ArgumentCaptor<Driver> driverArgCaptor = ArgumentCaptor.forClass(Driver.class);

    private UserAccount userAccount;
    private Driver driver;
    private Cnh cnh;
    private Customer customer;

    private DriverResponseDTO driverResponseDTO;

    private String driverEmail;

    @Nested
    class getAllDrivers {

        @Nested
        class successCases {
            PageRequest pageable;
            PageImpl<Driver> mockPage;

            @BeforeEach
            void setUp() {
                pageable = PageRequest.of(0, 15);
                mockPage = new PageImpl<>(List.of(driver), pageable, 20);
            }

            @Test
            @DisplayName("deve retornar o resultado mapeado dos motoristas quando o tenant está corretamente setado")
            void shouldReturnMappedDriversPageWhenTenantIsSet() {
                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(null, null, null, null, null, null, pageable);

                // page
                assertNotNull(result);
                assertEquals(driverResponseDTO, result.getContent().getFirst());
                assertEquals(1, result.getContent().size());
                assertTrue(result.isFirst());
                assertFalse(result.isLast());

                // resultado
                assertEquals(result.getContent().getFirst().id(), driver.getId());

                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(pageable)
                );

                verify(driverResponseMapper, times(1)).toDTO(any());
            }

            @Test
            @DisplayName("deve normalizar o email recebido antes de passar para a query")
            void shouldTrimAndLowercaseEmailBeforeQuerying() {
                String email = " TesTe@driveR.com";
                String normalizedEmail = "teste@driver.com";

                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(normalizedEmail),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(email, null, null, null, null, null, pageable);

                // resultado
                assertEquals(result.getContent().getFirst().id(), driver.getId());

                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(normalizedEmail),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(pageable)
                );

                verify(driverResponseMapper, times(1)).toDTO(any());
            }

            @Test
            @DisplayName("deve converter os campos vazios para nulos")
            void shouldConvertBlankFiltersToNull() {
                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(driverEmail),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(driverEmail, " ", " ", " ", " ", null, pageable);

                // resultado
                assertEquals(result.getContent().getFirst().id(), driver.getId());

                // os demais campos que foram informados como Blank ou null devem ser nulos
                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(driverEmail),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(pageable)
                );

                verify(driverResponseMapper, times(1)).toDTO(any());
            }

            static Stream<Arguments> untrimmedFilters() {
                return Stream.of(
                        Arguments.of(
                                "espaços nas bordas, preservando os espaços internos",
                                "  Carlos  ", " Souza", "Centro   ", "  Feira de Santana ",
                                "Carlos", "Souza", "Centro", "Feira de Santana"),
                        Arguments.of(
                                "tabs e quebras de linha (\\t, \\n, \\r)",
                                "\tCarlos\n", "\r\nSouza\t", "\tCentro \n", "\n Feira de Santana\r",
                                "Carlos", "Souza", "Centro", "Feira de Santana"),
                        Arguments.of(
                                "caracteres de controle <= U+0020 (\\f, \\u000B, \\u0000)",
                                "\fCarlos\u000B", "\u0000Souza", "Centro\f", "\u000BFeira de Santana\u0000",
                                "Carlos", "Souza", "Centro", "Feira de Santana"),
                        Arguments.of(
                                "acentos, apóstrofos e caixa são preservados (sem lowercase)",
                                "  JOÃO ", " d'Ávila  ", "\tSão José\n", " Vitória da Conquista ",
                                "JOÃO", "d'Ávila", "São José", "Vitória da Conquista"),
                        Arguments.of(
                                "apenas um campo preenchido, os demais nulos",
                                "  Conceição  ", null, null, null,
                                "Conceição", null, null, null)
                );
            }

            @ParameterizedTest(name = "[{index}] {0}")
            @MethodSource("untrimmedFilters")
            @DisplayName("deve remover espaços e caracteres de controle das bordas dos filtros antes de passar para a query")
            void shouldTrimFilterValues(String description,
                                        String name, String lastName, String neighborhood, String areaOfActivity,
                                        String expectedName, String expectedLastName, String expectedNeighborhood, String expectedAreaOfActivity) {
                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(null, name, lastName, neighborhood, areaOfActivity, null, pageable);

                // resultado
                assertEquals(driver.getId(), result.getContent().getFirst().id());

                // os valores devem chegar na query exatamente como o esperado: sem bordas, mas com o conteúdo intacto
                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        isNull(),
                        eq(expectedName),
                        eq(expectedLastName),
                        eq(expectedNeighborhood),
                        eq(expectedAreaOfActivity),
                        isNull(),
                        eq(pageable)
                );

                verify(driverResponseMapper, times(1)).toDTO(any());
            }

            @Test
            @DisplayName("deve converter o Enum para um array de Strings, pegando pelo método 'name' quando os turnos são informados")
            void shouldConvertShiftsToNameArrayWhenShiftsAreProvided() {
                Set<Shift> driverShiftsEnum = Set.of(Shift.MORNING, Shift.NIGHT);
                String[] driverShiftStrArr = driverShiftsEnum.stream().map(Enum::name).toArray(String[]::new);

                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(driverEmail),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(driverShiftStrArr),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(driverEmail, null, null, null, null, driverShiftsEnum, pageable);

                // resultado
                assertEquals(result.getContent().getFirst().id(), driver.getId());

                // os demais campos que foram informados como Blank ou null devem ser nulos
                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(driverEmail),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(driverShiftStrArr),
                        eq(pageable)
                );

                verify(driverResponseMapper, times(1)).toDTO(any());
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("deve passar nulo para os turnos quando forem vazios ou nulos")
            void shouldPassNullShiftsWhenShiftsAreNullOrEmpty(Set<Shift> driverShifts) {
                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(driverEmail),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(driverEmail, null, null, null, null, driverShifts, pageable);

                // resultado
                assertEquals(result.getContent().getFirst().id(), driver.getId());

                // os demais campos que foram informados como Blank ou null devem ser nulos
                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        eq(driverEmail),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(pageable)
                );

                verify(driverResponseMapper, times(1)).toDTO(any());

            }

            @Test
            @DisplayName("deve ignorar a ordenação recebida e manter apenas o número e o tamanho da página")
            void shouldIgnoreSortAndKeepPageNumberAndSize() {
                PageRequest sortedPageable = PageRequest.of(2, 10, Sort.by(Sort.Direction.DESC, "name").and(Sort.by("createdAt")));

                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(Pageable.class)
                )).thenReturn(mockPage);

                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                Page<DriverResponseDTO> result = driverService.getAllDrivers(null, null, null, null, null, null, sortedPageable);

                // resultado
                assertEquals(driver.getId(), result.getContent().getFirst().id());

                ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        pageableCaptor.capture()
                );

                Pageable pageableSent = pageableCaptor.getValue();

                // número e tamanho da página preservados
                assertEquals(2, pageableSent.getPageNumber());
                assertEquals(10, pageableSent.getPageSize());

                // ordenação recebida descartada
                assertTrue(pageableSent.getSort().isUnsorted());
                assertNotEquals(sortedPageable, pageableSent);

                verify(driverResponseMapper, times(1)).toDTO(any());
            }

            @Test
            @DisplayName("deve retornar uma página vazia quando nenhum motorista corresponder aos filtros")
            void shouldReturnEmptyPageWhenNoDriversMatch() {
                String unknownName = "Inexistente";

                when(driverRepository.findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        eq(pageable)
                )).thenReturn(Page.empty(pageable));

                Page<DriverResponseDTO> result = driverService.getAllDrivers(null, unknownName, null, null, null, null, pageable);

                // página vazia, mas nunca nula
                assertNotNull(result);
                assertTrue(result.isEmpty());
                assertTrue(result.getContent().isEmpty());
                assertEquals(0, result.getTotalElements());
                assertEquals(0, result.getTotalPages());

                // metadados de paginação preservados
                assertEquals(pageable.getPageNumber(), result.getNumber());
                assertEquals(pageable.getPageSize(), result.getSize());

                verify(driverRepository, times(1)).findAllByOptionalParameters(
                        eq(getCurrentTenant()),
                        isNull(),
                        eq(unknownName),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(pageable)
                );

                // sem resultados, nada para mapear
                verifyNoInteractions(driverResponseMapper);
            }
        }

        @Test
        void shouldThrowIllegalStateExceptionWhenTenantIsNull() {
            // remove tenant
            setCurrentTenant(null);

            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> driverService.getAllDrivers(null, null, null, null, null, null, null));

            assertEquals("Usuário sem Customer vinculado", ex.getMessage());

            verifyNoInteractions(driverRepository, driverResponseMapper);
        }
    }

    @Nested
    class getDriversByStatus {

        PageRequest pageable;
        PageImpl<Driver> mockPage;

        @BeforeEach
        void setUp() {
            pageable = PageRequest.of(0, 15);
            mockPage = new PageImpl<>(List.of(driver), pageable, 20);
        }

        private static Stream<Arguments> validStatusProvider() {
            return Stream.of(
                    Arguments.of(GeneralStatus.INACTIVE),
                    Arguments.of(GeneralStatus.ACTIVE)
            );
        }

        @ParameterizedTest
        @MethodSource("validStatusProvider")
        void shouldReturnDriversWithGivenStatus(GeneralStatus status) {
            driverResponseDTO = new DriverResponseDTO(null, null, null, null, null, null, null, null, null, null, null, null, null, status);

            when(driverRepository.findAllByStatus(status, pageable)).thenReturn(mockPage);
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            Page<DriverResponseDTO> result = driverService.getDriversByStatus(status, pageable);

            // page
            assertNotNull(result);
            assertEquals(driverResponseDTO, result.getContent().getFirst());
            assertEquals(1, result.getContent().size());
            assertTrue(result.isFirst());
            assertFalse(result.isLast());

            // resultado
            assertEquals(status, result.getContent().getFirst().status());

            verify(driverRepository, times(1)).findAllByStatus(status, pageable);

            verify(driverResponseMapper, times(1)).toDTO(any());
        }
        
        @Test
        void shouldDefaultToActiveStatusWhenStatusIsNull() {
            when(driverRepository.findAllByStatus(GeneralStatus.ACTIVE, pageable)).thenReturn(mockPage);
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            Page<DriverResponseDTO> result = driverService.getDriversByStatus(null, pageable);

            // page
            assertNotNull(result);
            assertEquals(driverResponseDTO, result.getContent().getFirst());
            assertEquals(1, result.getContent().size());
            assertTrue(result.isFirst());
            assertFalse(result.isLast());

            // resultado
            assertEquals(GeneralStatus.ACTIVE, result.getContent().getFirst().status());

            verify(driverRepository, times(1)).findAllByStatus(GeneralStatus.ACTIVE, pageable);

            verify(driverResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldPassPageableUnchangedToRepository() {
            PageRequest sortedPageable = PageRequest.of(3, 7, Sort.by(Sort.Direction.DESC, "name").and(Sort.by("createdAt")));

            when(driverRepository.findAllByStatus(eq(GeneralStatus.ACTIVE), any(Pageable.class))).thenReturn(mockPage);
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            driverService.getDriversByStatus(GeneralStatus.ACTIVE, sortedPageable);

            ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);

            verify(driverRepository, times(1)).findAllByStatus(eq(GeneralStatus.ACTIVE), pageableCaptor.capture());

            Pageable pageableSent = pageableCaptor.getValue();

            // mesma instância, sem recriação
            assertSame(sortedPageable, pageableSent);

            // número, tamanho e ordenação preservados
            assertEquals(3, pageableSent.getPageNumber());
            assertEquals(7, pageableSent.getPageSize());
            assertEquals(sortedPageable.getSort(), pageableSent.getSort());
            assertEquals(Sort.Direction.DESC, Objects.requireNonNull(pageableSent.getSort().getOrderFor("name")).getDirection());
            assertEquals(Sort.Direction.ASC, Objects.requireNonNull(pageableSent.getSort().getOrderFor("createdAt")).getDirection());
        }

        @Test
        void shouldReturnEmptyPageWhenNoDriversFound() {
            when(driverRepository.findAllByStatus(GeneralStatus.INACTIVE, pageable)).thenReturn(Page.empty(pageable));

            Page<DriverResponseDTO> result = driverService.getDriversByStatus(GeneralStatus.INACTIVE, pageable);

            // página vazia, mas nunca nula
            assertNotNull(result);
            assertTrue(result.isEmpty());
            assertTrue(result.getContent().isEmpty());
            assertEquals(0, result.getTotalElements());
            assertEquals(0, result.getTotalPages());

            // metadados de paginação preservados
            assertEquals(pageable.getPageNumber(), result.getNumber());
            assertEquals(pageable.getPageSize(), result.getSize());

            verify(driverRepository, times(1)).findAllByStatus(GeneralStatus.INACTIVE, pageable);

            // sem resultados, nada para mapear
            verifyNoInteractions(driverResponseMapper);
        }
    }

    @Nested
    class getDriverById {

        @Test
        void shouldReturnDriverWhenIdExists() {
            when(driverRepository.findById(driver.getId())).thenReturn(Optional.of(driver));
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            DriverResponseDTO result = driverService.getDriverById(driver.getId());

            assertNotNull(result);

            assertEquals(driver.getId(), result.id());

            verify(driverRepository, times(1)).findById(any());
            verify(driverResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenDriverDoesNotExist() {
            when(driverRepository.findById(driver.getId())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> driverService.getDriverById(driver.getId()));

            assertEquals("Driver não encontrado", ex.getMessage());

            verifyNoMoreInteractions(driverRepository);

            verifyNoInteractions(driverResponseMapper);
        }
    }

    @Nested
    class getDriverByCpf {

        @Test
        void shouldReturnDriverWhenCpfIsFormatted() {
            CpfSearchRequestDTO originalCpf = new CpfSearchRequestDTO("529.982.247-25");
            CpfSearchRequestDTO formattedCpf = new CpfSearchRequestDTO("52998224725");

            when(driverRepository.findByCpf(formattedCpf.cpf())).thenReturn(Optional.of(driver));
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            DriverResponseDTO result = driverService.getDriverByCpf(originalCpf);

            assertEquals(formattedCpf.cpf(), result.cpf());

            verify(driverRepository, times(1)).findByCpf(eq(formattedCpf.cpf()));
            verify(driverResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldReturnDriverWhenCpfHasOnlyDigits() {
            CpfSearchRequestDTO digitsOnlyCpf = new CpfSearchRequestDTO("52998224725");

            when(driverRepository.findByCpf(digitsOnlyCpf.cpf())).thenReturn(Optional.of(driver));
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            DriverResponseDTO result = driverService.getDriverByCpf(digitsOnlyCpf);

            assertNotNull(result);
            assertEquals(driver.getId(), result.id());

            assertEquals(digitsOnlyCpf.cpf(), result.cpf());

            verify(driverRepository, times(1)).findByCpf(eq(digitsOnlyCpf.cpf()));
            verify(driverResponseMapper, times(1)).toDTO(driver);
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenCpfNotFound() {
            when(driverRepository.findByCpf(any())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> driverService.getDriverByCpf(new CpfSearchRequestDTO("923=2342.234-11")));

            assertEquals("Driver não encontrado", ex.getMessage());

            verifyNoMoreInteractions(driverRepository);

            verifyNoInteractions(driverResponseMapper);
        }
    }
    
    @Nested
    class getDriverByCnhNumber {

        @Test
        void shouldReturnDriverWhenCnhNumberIsFormatted() {
            CnhNumberSearchRequestDTO unformattedDto = new CnhNumberSearchRequestDTO("045.123.789-60");
            CnhNumberSearchRequestDTO formattedDto = new CnhNumberSearchRequestDTO("04512378960");

            when(driverRepository.findByCnhNumber(formattedDto.cnhNumber())).thenReturn(Optional.of(driver));
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            DriverResponseDTO result = driverService.getDriverByCnhNumber(unformattedDto);

            assertEquals(formattedDto.cnhNumber(), result.cnhResponse().cnhNumber());

            verify(driverRepository, times(1)).findByCnhNumber(eq(formattedDto.cnhNumber()));
            verify(driverResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldReturnDriverWhenCnhNumberHasOnlyDigits() {
            CnhNumberSearchRequestDTO digitsOnlyDto = new CnhNumberSearchRequestDTO("04512378960");

            when(driverRepository.findByCnhNumber(digitsOnlyDto.cnhNumber())).thenReturn(Optional.of(driver));
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            DriverResponseDTO result = driverService.getDriverByCnhNumber(digitsOnlyDto);

            assertNotNull(result);
            assertEquals(driver.getId(), result.id());
            assertEquals(digitsOnlyDto.cnhNumber(), result.cnhResponse().cnhNumber());

            // o número só com dígitos deve chegar na query sem nenhuma alteração
            verify(driverRepository, times(1)).findByCnhNumber(eq(digitsOnlyDto.cnhNumber()));
            verify(driverResponseMapper, times(1)).toDTO(driver);
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenCnhNumberNotFound() {
            CnhNumberSearchRequestDTO unknownDto = new CnhNumberSearchRequestDTO("999.888.777-66");
            String normalizedCnhNumber = "99988877766";

            when(driverRepository.findByCnhNumber(normalizedCnhNumber)).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> driverService.getDriverByCnhNumber(unknownDto));

            assertEquals("Driver não encontrado", ex.getMessage());

            // a busca deve ter sido feita com o número já normalizado
            verify(driverRepository, times(1)).findByCnhNumber(eq(normalizedCnhNumber));
            verifyNoMoreInteractions(driverRepository);

            verifyNoInteractions(driverResponseMapper);
        }
    }
    
    @Nested
    class getDriversWithCnhExpiringSoon {

        @Test
        @DisplayName("deve passar ao repositório com as mesmas caregorias e as mesmas datas de limite")
        void shouldDelegateToRepositoryWithSameCategoriesAndThresholdDate() {
            Set<CnhCategory> cnhCategories = Set.of(CnhCategory.CATEGORY_E);
            LocalDate threshold = LocalDate.now().plusDays(3);
            DriverCnhExpirationDTO driverCnhExpirationDTO = new DriverCnhExpirationDTO(driver.getId(), "teste", "silva", cnh.getId(), threshold);

            when(driverRepository.findDriversWithCnhExpiringUntil(cnhCategories, threshold)).thenReturn(List.of(driverCnhExpirationDTO));

            List<DriverCnhExpirationDTO> result = driverService.getDriversWithCnhExpiringSoon(cnhCategories, threshold);

            assertNotNull(result);

            assertEquals(result.getFirst(), driverCnhExpirationDTO);

            verify(driverRepository, times(1)).findDriversWithCnhExpiringUntil(eq(cnhCategories), eq(threshold));

        }

        @Test
        void shouldReturnEmptyListWhenNoDriversHaveCnhExpiring() {
            when(driverRepository.findDriversWithCnhExpiringUntil(any(), any())).thenReturn(List.of());

            List<DriverCnhExpirationDTO> result = driverService.getDriversWithCnhExpiringSoon(Set.of(), LocalDate.now().plusDays(3));

            assertNotNull(result);
            assertTrue(result.isEmpty());

            verify(driverRepository, times(1)).findDriversWithCnhExpiringUntil(any(), any());

        }
    }

    @Nested
    class getCurrentDriver {

        @Test
        void shouldReturnCurrentDriverWhenAuthenticated() {
            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
            when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

            DriverResponseDTO result = driverService.getCurrentDriver();

            assertEquals(result.id(), driver.getId());

            verify(driverRepository, times(1)).findByEmail(eq(driverEmail));
            verify(driverResponseMapper, times(1)).toDTO(any());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenDriverNotFoundForEmail() {
            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> driverService.getCurrentDriver());

            assertEquals("Motorista não encontrado para o email: " + driverEmail, ex.getMessage());

            // a busca deve usar o email do usuário autenticado
            verify(driverRepository, times(1)).findByEmail(eq(driverEmail));
            verifyNoMoreInteractions(driverRepository);

            verifyNoInteractions(driverResponseMapper);
        }

        @Test
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
            SecurityContextHolder.getContext().setAuthentication(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> driverService.getCurrentDriver());

            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(driverRepository, driverResponseMapper);
        }
    }

    @Nested
    class createForExistingAccount {
        DriverProfileDTO profileDTO;
        CnhRequestDTO cnhRequestDTO;

        @BeforeEach
        void setUp() {
            AddressRequestDTO addressRequestDTO = new AddressRequestDTO(
                    "Avenida Getúlio Vargas",
                    1250,
                    "Centro",
                    "Feira de Santana",
                    "44001525",
                    "Apto 302"
            );

            cnhRequestDTO = new CnhRequestDTO(
                    "04512378960",
                    Set.of(CnhCategory.CATEGORY_B, CnhCategory.CATEGORY_D),
                    LocalDate.now().plusYears(3),
                    LocalDate.of(2010, 5, 14)
            );

            DriverAcceptDTO driverAcceptDTO = new DriverAcceptDTO(
                    "Carlos",
                    "Souza",
                    "52998224725",
                    "(75) 99887-7665",
                    LocalDate.of(1985, 7, 22),
                    addressRequestDTO,
                    cnhRequestDTO
            );

            // dados definidos pelo customer no convite
            DriverInvitationDTO driverInvitationDTO = new DriverInvitationDTO(
                    Set.of(Shift.MORNING, Shift.AFTERNOON),
                    "Feira de Santana"
            );

            profileDTO = new DriverProfileDTO(driverAcceptDTO, driverInvitationDTO);
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve criar um motorista quando os dados são válidos e está dentro dos limites de cadastro")
            void shouldCreateDriverWhenDataIsValidAndBelowLimit() {
                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileDTO)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(savedValue.getId(), result.getId());
                assertEquals(savedValue.getTelephone(), result.getTelephone());
                assertEquals(savedValue.getCpf(), result.getCpf());
                assertEquals(savedValue.getCnh(), result.getCnh());
                assertEquals(savedValue.getCustomerId(), result.getCustomerId());
                assertEquals(GeneralStatus.ACTIVE, savedValue.getStatus());

                verify(driverRepository, times(1)).countDriverInThisCustomer(eq(getCurrentTenant()));
                verify(customerRepository, times(1)).findById(eq(getCurrentTenant()));
                verify(driverRequestMapper, times(1)).toEntity(any());
                verify(cnhService, times(1)).createCnh(eq(cnhRequestDTO), eq(getCurrentTenant()));
            }

            @Test
            @DisplayName("deve criar a CNH do motorista com os dados providos do dto de request da CNH e do customerId")
            void shouldCreateCnhWithCnhRequestAndCustomerId() {
                driver.setCnh(null);

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileDTO)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(savedValue.getCnh(), result.getCnh());

                verify(driverRepository, times(1)).countDriverInThisCustomer(eq(getCurrentTenant()));
                verify(cnhService, times(1)).createCnh(eq(cnhRequestDTO), eq(getCurrentTenant()));

            }

            @Test
            @DisplayName("deve normalizar o telefone antes de checar duplicidade e realizar o save")
            void shouldNormalizeTelephoneBeforeCheckingDuplicityAndSaving() {
                String normalizedTelephone = "+5575998877665";

                driver.setTelephone(profileDTO.driverAccept().telephone());

                when(driverRepository.existsByTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileDTO)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                verify(driverRepository, times(1)).existsByTelephoneIgnoringTenant(eq(normalizedTelephone));

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(normalizedTelephone, savedValue.getTelephone());
            }

            @ParameterizedTest(name = "[{index}] {0} -> {1}")
            @CsvSource({
                    "'+55 (75) 99887-7665', +5575998877665",
                    "'+5575998877665',      +5575998877665",
                    "'5575998877665',       +5575998877665",
                    
                    "'+55 75 3222-1234',    +557532221234"
            })
            @DisplayName("Deve manter o código do país quando o telefone já levar (+55...) ao invés de (+5555...)")
            void shouldKeepCountryCodeWhenTelephoneAlreadyHasIt(String rawTelephone, String normalizedTelephone) {
                DriverAcceptDTO originalAccept = profileDTO.driverAccept();

                DriverAcceptDTO acceptWithCountryCode = new DriverAcceptDTO(
                        originalAccept.name(),
                        originalAccept.lastName(),
                        originalAccept.cpf(),
                        rawTelephone,
                        originalAccept.birthdate(),
                        originalAccept.addressRequest(),
                        originalAccept.cnhRequest()
                );
                DriverProfileDTO profileWithCountryCode = new DriverProfileDTO(acceptWithCountryCode, profileDTO.driverInvitation());

                driver.setTelephone(rawTelephone);

                when(driverRepository.existsByTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileWithCountryCode)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileWithCountryCode);

                assertNotNull(result);

                verify(driverRepository, times(1)).existsByTelephoneIgnoringTenant(eq(normalizedTelephone));

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(normalizedTelephone, savedValue.getTelephone());

                // o código do país não pode ser duplicado (+5555...)
                assertFalse(savedValue.getTelephone().startsWith("+5555"));
            }

            @ParameterizedTest(name = "[{index}] {0} -> {1}")
            @CsvSource({
                    // celular (11 dígitos): começa com 55, mas é o DDD, não o código do país
                    "'(55) 99123-4567', +5555991234567",
                    "'55991234567',     +5555991234567",
                    // fixo (10 dígitos)
                    "'(55) 3222-1234',  +555532221234"
            })
            @DisplayName("Deve adicionar o código do país quando o telefone possui o ddd 55")
            void shouldAddCountryCodeWhenTelephoneHasDdd55(String rawTelephone, String normalizedTelephone) {
                DriverAcceptDTO originalAccept = profileDTO.driverAccept();

                // mesmo dto do setUp, trocando apenas o telefone por um com DDD 55 e sem código do país
                DriverAcceptDTO acceptWithDdd55 = new DriverAcceptDTO(
                        originalAccept.name(),
                        originalAccept.lastName(),
                        originalAccept.cpf(),
                        rawTelephone,
                        originalAccept.birthdate(),
                        originalAccept.addressRequest(),
                        originalAccept.cnhRequest()
                );
                DriverProfileDTO profileWithDdd55 = new DriverProfileDTO(acceptWithDdd55, profileDTO.driverInvitation());

                // simula o mapper copiando o telefone cru do dto
                driver.setTelephone(rawTelephone);

                when(driverRepository.existsByTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileWithDdd55)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileWithDdd55);

                assertNotNull(result);

                // o "55" inicial não pode ser confundido com o código do país
                verify(driverRepository, times(1)).existsByTelephoneIgnoringTenant(eq(normalizedTelephone));

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(normalizedTelephone, savedValue.getTelephone());
                assertTrue(savedValue.getTelephone().startsWith("+5555"));
            }

            @Test
            @DisplayName("deve normalizar o cpf antes de realizar a checagem e o salvamento")
            void shouldNormalizeCpfBeforeCheckingDuplicityAndSaving() {
                String rawCpf = "529.982.247-25";
                String normalizedCpf = "52998224725";

                DriverAcceptDTO originalAccept = profileDTO.driverAccept();

                // mesmo dto do setUp, trocando apenas o cpf
                DriverAcceptDTO acceptWithRawCpf = new DriverAcceptDTO(
                        originalAccept.name(),
                        originalAccept.lastName(),
                        rawCpf,
                        originalAccept.telephone(),
                        originalAccept.birthdate(),
                        originalAccept.addressRequest(),
                        originalAccept.cnhRequest()
                );
                DriverProfileDTO profileWithRawCpf = new DriverProfileDTO(acceptWithRawCpf, profileDTO.driverInvitation());

                // simula o mapper copiando o cpf cru do dto, para garantir que o service sobrescreve com o normalizado
                driver.setCpf(rawCpf);

                when(driverRepository.existsByCpfIgnoringTenant(normalizedCpf)).thenReturn(false);

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileWithRawCpf)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileWithRawCpf);

                assertNotNull(result);

                // checagem de duplicidade feita com o cpf já normalizado
                verify(driverRepository, times(1)).existsByCpfIgnoringTenant(eq(normalizedCpf));

                // cpf salvo já normalizado
                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(normalizedCpf, savedValue.getCpf());
            }

            @Test
            @DisplayName("deve normalizar o cnh number antes de realizar a checagem e o salvamento")
            void shouldNormalizeCnhNumberBeforeCheckingDuplicity() {
                String rawCnhNumber = "045.123.789-60";
                String normalizeCnhNumber = "04512378960";

                DriverAcceptDTO originalAccept = profileDTO.driverAccept();

                // o número da cnh fica dentro do dto de request da cnh, não no campo do cpf
                CnhRequestDTO cnhRequestWithRawNumber = new CnhRequestDTO(
                        rawCnhNumber,
                        cnhRequestDTO.cnhCategories(),
                        cnhRequestDTO.cnhExpirationDate(),
                        cnhRequestDTO.cnhFirstIssueDate()
                );

                DriverAcceptDTO acceptWithRawCnhNumber = new DriverAcceptDTO(
                        originalAccept.name(),
                        originalAccept.lastName(),
                        originalAccept.cpf(),
                        originalAccept.telephone(),
                        originalAccept.birthdate(),
                        originalAccept.addressRequest(),
                        cnhRequestWithRawNumber
                );
                DriverProfileDTO profileWithRawCnhNumber = new DriverProfileDTO(acceptWithRawCnhNumber, profileDTO.driverInvitation());

                when(driverRepository.existsByCnhNumberIgnoringTenant(normalizeCnhNumber)).thenReturn(false);

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(1L);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileWithRawCnhNumber)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestWithRawNumber, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileWithRawCnhNumber);

                assertNotNull(result);

                // checagem de duplicidade feita com o número da cnh já normalizado
                verify(driverRepository, times(1)).existsByCnhNumberIgnoringTenant(eq(normalizeCnhNumber));
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(eq(rawCnhNumber));
            }

            @Test
            @DisplayName("deve criar o motorista quando a quantidade cadastrada estiver exatamente um abaixo do limite do plano")
            void shouldCreateDriverWhenCountIsOneBelowLimit() {
                long driverLimit = customer.getPlan().getMaxDrivers();

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn(driverLimit - 1);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileDTO)).thenReturn(driver);

                when(cnhService.createCnh(cnhRequestDTO, getCurrentTenant())).thenReturn(cnh);

                when(driverRepository.save(driver)).thenReturn(driver);

                Driver result = driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO);

                assertNotNull(result);

                // não deve lançar exception de limite e deve seguir até o save
                verify(driverRepository, times(1)).countDriverInThisCustomer(eq(getCurrentTenant()));
                verify(customerRepository, times(1)).findById(eq(getCurrentTenant()));
                verify(driverRepository, times(1)).save(driverArgCaptor.capture());

                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(getCurrentTenant(), savedValue.getCustomerId());
                assertEquals(GeneralStatus.ACTIVE, savedValue.getStatus());
            }
        }

        @Nested
        class errorCases {

            @Test
            @DisplayName("deve lançar bad request quando o user já existir com um perfil de driver")
            void shouldThrowDuplicateResourceExceptionWhenUserAccountAlreadyHasDriverProfile() {
                when(driverRepository.existsByUserAccountIdIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("Já existe esse driver cadastrado no sistema", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verifyNoMoreInteractions(driverRepository);

                verifyNoInteractions(driverRequestMapper, customerRepository, cnhService);
            }

            @Test
            @DisplayName("deve lançar bad request quando o telefone já existir")
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyExists() {
                when(driverRepository.existsByTelephoneIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("O telefone informado já está em uso por outro usuário.", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verify(driverRepository, never()).existsByCpfIgnoringTenant(any());
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verifyNoInteractions(driverRequestMapper, customerRepository, cnhService);
            }

            @Test
            @DisplayName("deve lançar bad request quando o cpf já existir")
            void shouldThrowDuplicateResourceExceptionWhenCpfAlreadyExists() {
                when(driverRepository.existsByCpfIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("O CPF informado já está em uso por outro usuário.", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verifyNoInteractions(driverRequestMapper, customerRepository, cnhService);
            }

            @Test
            @DisplayName("deve lançar bad request quando o número de CNH já existir")
            void shouldThrowDuplicateResourceExceptionWhenCnhNumberAlreadyExists() {
                when(driverRepository.existsByCnhNumberIgnoringTenant(any())).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("O número de CNH informado já está em uso por outro usuário.", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, customerRepository, cnhService);
            }

            @Test
            @DisplayName("deve lançar unprocessable entity quando o limite de cadastro de motoristas chegar")
            void shouldThrowEntityLimitExceededExceptionWhenLimitIsReached() {
                int maxDrivers = customer.getPlan().getMaxDrivers();

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn((long) maxDrivers);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("O limite de cadastro para Motoristas no seu plano foi atingido. Para mais cadastros faça um upgrade ou personalize seu plano.", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, cnhService);
            }

            @Test
            @DisplayName("deve lançar unprocessable entity quando o limite de cadastro de motoristas for excedido")
            void shouldThrowEntityLimitExceededExceptionWhenCountExceedsLimit() {
                int maxDrivers = customer.getPlan().getMaxDrivers() + 1;

                when(driverRepository.countDriverInThisCustomer(getCurrentTenant())).thenReturn((long) maxDrivers);
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                EntityLimitExceededException ex = assertThrows(EntityLimitExceededException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("O limite de cadastro para Motoristas no seu plano foi atingido. Para mais cadastros faça um upgrade ou personalize seu plano.", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, cnhService);
            }

            @Test
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("Customer não encontrado", ex.getMessage());

                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, cnhService);
            }

            @Test
            @DisplayName("deve propagar a exception quando a criação da cnh lançar exception")
            void shouldPropagateExceptionWhenCnhCreationFails() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(driverRequestMapper.toEntity(profileDTO)).thenReturn(driver);

                when(cnhService.createCnh(any(), any())).thenThrow(new RuntimeException("Erro lançado pelo CnhService"));

                RuntimeException ex = assertThrows(RuntimeException.class, () -> driverService.createForExistingAccount(userAccount, getCurrentTenant(), profileDTO));

                assertEquals("Erro lançado pelo CnhService", ex.getMessage());

                verify(driverRepository, never()).save(any());
            }
        }
    }

    @Nested
    class updateCurrentDriver {
        DriverUpdateDTO driverUpdateDTO;
        CnhUpdateDTO cnhUpdateDTO;

        @BeforeEach
        void setUp() {
            AddressUpdateDTO addressUpdateDTO = new AddressUpdateDTO(
                    "Rua Conselheiro Franco",
                    845,
                    "Kalilândia",
                    "Feira de Santana",
                    "44025010",
                    "Casa 02"
            );

            cnhUpdateDTO = new CnhUpdateDTO(
                    "98765432100",
                    Set.of(CnhCategory.CATEGORY_D, CnhCategory.CATEGORY_E),
                    LocalDate.now().plusYears(5),
                    LocalDate.of(2010, 5, 14)
            );

            driverUpdateDTO = new DriverUpdateDTO(
                    "carlos.souza@gmail.com",
                    "novaSenha@2026",
                    "Carlos",
                    "Oliveira",
                    "11144477735",
                    "75991234567",
                    "Santo Estevão",
                    LocalDate.of(1985, 7, 22),
                    addressUpdateDTO,
                    cnhUpdateDTO
            );
        }

        @Nested
        @DisplayName("cenários de sucesso geral no update do motorista atual")
        class successCases {

            @Test
            @DisplayName("deve atualizar email, telefone, cpf, cnh e senha do motorista quando os dados são válidos")
            void shouldUpdateDriverWhenDataIsValid() {
                String encodedPass = "74dfhjdf1232%%&¨3283";

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(passwordEncoder.encode(driverUpdateDTO.password())).thenReturn(encodedPass);
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                DriverResponseDTO result = driverService.updateCurrentDriver(driverUpdateDTO);

                assertEquals(driverResponseDTO, result);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(driver.getId(), savedValue.getId());

                // campos tratados diretamente pelo service
                assertEquals("carlos.souza@gmail.com", savedValue.getUserAccount().getEmail());
                assertEquals("+5575991234567", savedValue.getTelephone());
                assertEquals("11144477735", savedValue.getCpf());
                assertEquals("98765432100", savedValue.getCnh().getCnhNumber());

                // checagens de duplicidade feitas com os valores novos e normalizados
                verify(userAccountRepository, times(1)).existsByEmail(eq("carlos.souza@gmail.com"));
                verify(driverRepository, times(1)).existsByTelephoneIgnoringTenant(eq("+5575991234567"));
                verify(driverRepository, times(1)).existsByCpfIgnoringTenant(eq("11144477735"));
                verify(driverRepository, times(1)).existsByCnhNumberIgnoringTenant(eq("98765432100"));

                verify(userAccountService, times(1)).changePassword(userAccount, encodedPass);

                // demais campos (nome, sobrenome, endereço...) são delegados ao mapper
                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(driverUpdateDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("deve realizar o encode e update da senha quando ela for informada")
            void shouldEncodeAndUpdatePasswordWhenPasswordIsProvided() {
                String encodedPassword = "74dfhjdf1232%%&¨3283";

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(passwordEncoder.encode(driverUpdateDTO.password())).thenReturn(encodedPassword);
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(driverUpdateDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertNotEquals(driverUpdateDTO.password(), savedValue.getUserAccount().getPassword());

                verify(passwordEncoder, times(1)).encode(eq("novaSenha@2026"));
                verify(userAccountService, times(1)).changePassword(userAccount, encodedPassword);

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(driverUpdateDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("não deve alterar a senha quando ela for informada em branco")
            void shouldNotChangePasswordWhenPasswordIsNullOrBlank() {
                String currentPassword = userAccount.getPassword();

                DriverUpdateDTO dtoWithBlankPassword = new DriverUpdateDTO(
                        driverUpdateDTO.email(),
                        "   ",
                        driverUpdateDTO.name(),
                        driverUpdateDTO.lastName(),
                        driverUpdateDTO.cpf(),
                        driverUpdateDTO.telephone(),
                        driverUpdateDTO.areaOfActivity(),
                        driverUpdateDTO.birthdate(),
                        driverUpdateDTO.addressUpdate(),
                        driverUpdateDTO.cnhUpdate()
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(dtoWithBlankPassword);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                // senha atual mantida
                assertEquals(currentPassword, savedValue.getUserAccount().getPassword());

                verifyNoInteractions(passwordEncoder);
            }
        }

        @Nested
        @DisplayName("cenários de sucesso para o bloco de email")
        class successEmailCases {

            @Test
            @DisplayName("deve realizar o update do email normalizando ele antes de salvar")
            void shouldLowercaseAndUpdateEmailWhenNewEmailIsNotRegistered() {
                DriverUpdateDTO unformattedEmailDTO = new DriverUpdateDTO(
                        "carloS.sOuzA@gmail.com",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(unformattedEmailDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertNotEquals("carloS.sOuzA@gmail.com", savedValue.getUserAccount().getEmail());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(unformattedEmailDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("não deve checar duplicidade do email quando ele difere do atual apenas por maiúsculas/minúsculas")
            void shouldNotCheckEmailDuplicityWhenEmailDiffersOnlyByCase() {
                DriverUpdateDTO sameEmailDifferentCaseDTO = new DriverUpdateDTO(
                        "DRIVER@Gmail.COM",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(sameEmailDifferentCaseDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(driverEmail, savedValue.getUserAccount().getEmail());

                verify(userAccountRepository, never()).existsByEmail(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(sameEmailDifferentCaseDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @ParameterizedTest
            @NullAndEmptySource
            void shouldKeepCurrentEmailWhenEmailIsNullOrBlank(String invalidEmail) {
                DriverUpdateDTO withInvalidEmail = new DriverUpdateDTO(
                        invalidEmail,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(withInvalidEmail);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(driverEmail, savedValue.getUserAccount().getEmail());

                verify(userAccountRepository, never()).existsByEmail(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(withInvalidEmail), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }
        }

        @Nested
        @DisplayName("cenários de sucesso para os blocos de telefone e cpf")
        class successTelephoneAndCpfCases {

            @Test
            @DisplayName("deve normalizar e atualizar o telefone quando ele não estiver cadastrado por outro usuário")
            void shouldNormalizeAndUpdateTelephoneWhenNotRegistered() {
                String rawTelephone = "75991234567";
                String normalizedTelephone = "+5575991234567";

                DriverUpdateDTO newTelephoneDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        rawTelephone,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.existsByTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(newTelephoneDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(normalizedTelephone, savedValue.getTelephone());

                // checagem de duplicidade feita com o telefone normalizado
                verify(driverRepository, times(1)).existsByTelephoneIgnoringTenant(eq(normalizedTelephone));

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(newTelephoneDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("não deve checar a duplicidade do telefone quando o telefone normalizado for igual ao telefone atual")
            void shouldNotCheckTelephoneDuplicityWhenNormalizedTelephoneIsSameAsCurrent() {
                String normalizedTelephone = "+5575991234567";

                driver.setTelephone(normalizedTelephone);

                DriverUpdateDTO newTelephoneDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        normalizedTelephone,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(newTelephoneDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(normalizedTelephone, savedValue.getTelephone());

                // checagem de duplicidade nunca deve ser chamada, com nenhum valor
                verify(driverRepository, never()).existsByTelephoneIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(newTelephoneDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @ParameterizedTest
            @NullAndEmptySource
            void shouldSkipTelephoneUpdateWhenTelephoneIsNullOrBlank(String telephone) {
                String currentTelephone = driver.getTelephone();

                DriverUpdateDTO newTelephoneDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        telephone,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(newTelephoneDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                // telefone atual mantido
                assertEquals(currentTelephone, savedValue.getTelephone());

                // checagem de duplicidade nunca deve ser chamada, com nenhum valor
                verify(driverRepository, never()).existsByTelephoneIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(newTelephoneDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("deve normalizar e atualizar o cpf quando ele não estiver cadastrado por outro usuário")
            void shouldNormalizeAndUpdateCpfWhenNotRegistered() {
                String rawCpf = "111.444.777-35";
                String normalizedCpf = "11144477735";

                DriverUpdateDTO newCpfDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        rawCpf,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.existsByCpfIgnoringTenant(normalizedCpf)).thenReturn(false);
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(newCpfDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                // cpf salvo já normalizado, nunca o valor cru
                assertEquals(normalizedCpf, savedValue.getCpf());

                // checagem de duplicidade feita com o cpf normalizado
                verify(driverRepository, times(1)).existsByCpfIgnoringTenant(eq(normalizedCpf));

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(newCpfDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("não deve checar a duplicidade do cpf quando o cpf normalizado for igual ao cpf atual")
            void shouldNotCheckCpfDuplicityWhenNormalizedCpfIsSameAsCurrent() {
                // mesmo cpf atual do motorista ("52998224725"), apenas com máscara
                String currentCpf = driver.getCpf();

                DriverUpdateDTO sameCpfDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        "529.982.247-25",
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(sameCpfDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(currentCpf, savedValue.getCpf());

                // o próprio cpf do motorista não pode ser tratado como duplicado
                verify(driverRepository, never()).existsByCpfIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(sameCpfDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("não deve alterar o cpf quando ele for informado em branco")
            void shouldSkipCpfUpdateWhenCpfIsNullOrBlank() {
                String currentCpf = driver.getCpf();

                DriverUpdateDTO blankCpfDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        "   ",
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(blankCpfDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                // cpf atual mantido
                assertEquals(currentCpf, savedValue.getCpf());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCpfIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(blankCpfDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }
        }
        
        @Nested
        @DisplayName("cenários de sucesso para o bloco de cnh")
        class successCnhCases {

            @Test
            void shouldNotChangeCnhWhenCnhUpdateIsNull() {
                Cnh actualDriverCnh = driver.getCnh();

                DriverUpdateDTO cnhUpdateDtoNull = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(cnhUpdateDtoNull);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(actualDriverCnh, savedValue.getCnh());

                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(cnhUpdateDtoNull), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            void shouldNormalizeAndUpdateCnhNumberWhenNotRegistered() {
                String unformattedCnhNumber = "987.654.321-33";

                cnhUpdateDTO = new CnhUpdateDTO(
                        unformattedCnhNumber,
                        Set.of(CnhCategory.CATEGORY_D, CnhCategory.CATEGORY_A),
                        LocalDate.now().plusYears(5),
                        LocalDate.of(2010, 5, 14)
                );

                DriverUpdateDTO cnhUpdateDtoNull = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        cnhUpdateDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(cnhUpdateDtoNull);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals("98765432133", savedValue.getCnh().getCnhNumber());

                verify(driverRepository, times(1)).existsByCnhNumberIgnoringTenant(eq("98765432133"));

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(cnhUpdateDtoNull), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("não deve checar a duplicidade do número de ngc quando o número já normalizado for igual ao atual")
            void shouldNotCheckCnhNumberDuplicityWhenNormalizedNumberIsSameAsCurrent() {
                DriverUpdateDTO cnhUpdateDtoNull = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        cnhUpdateDTO
                );

                driver.getCnh().setCnhNumber(cnhUpdateDTO.cnhNumber());

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(cnhUpdateDtoNull);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals("98765432100", savedValue.getCnh().getCnhNumber());

                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(cnhUpdateDtoNull), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @ParameterizedTest
            @NullAndEmptySource
            void shouldSkipCnhNumberUpdateWhenCnhNumberIsNullOrBlank(String cnhNumber) {
                String currentCnhNumber = driver.getCnh().getCnhNumber();

                CnhUpdateDTO blankCnhNumberDTO = new CnhUpdateDTO(
                        cnhNumber,
                        null,
                        null,
                        null
                );

                DriverUpdateDTO blankCnhNumberUpdateDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        blankCnhNumberDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(blankCnhNumberUpdateDTO);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                // número da cnh atual mantido
                assertEquals(currentCnhNumber, savedValue.getCnh().getCnhNumber());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(blankCnhNumberUpdateDTO), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            @DisplayName("deve adicionar novas categorias mantendo as que já existem")
            void shouldAddNewCategoriesToExistingOnes() {
                driver.getCnh().setCnhCategories(EnumSet.of(CnhCategory.CATEGORY_B));

                CnhUpdateDTO newCategoryDTO = new CnhUpdateDTO(
                        null,
                        Set.of(CnhCategory.CATEGORY_A),
                        null,
                        null
                );

                DriverUpdateDTO withNewCategory = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        newCategoryDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(withNewCategory);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(Set.of(CnhCategory.CATEGORY_A, CnhCategory.CATEGORY_B), savedValue.getCnh().getCnhCategories());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(withNewCategory), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @ParameterizedTest
            @NullAndEmptySource
            void shouldKeepCategoriesWhenCategoriesAreNullOrEmpty(Set<CnhCategory> cnhCategories) {
                CnhUpdateDTO newCategoryDTO = new CnhUpdateDTO(
                        null,
                        cnhCategories,
                        null,
                        null
                );

                DriverUpdateDTO withNewCategory = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        newCategoryDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(withNewCategory);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(driver.getCnh().getCnhCategories(), savedValue.getCnh().getCnhCategories());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(withNewCategory), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            void shouldUpdateExpirationDateWhenProvided() {
                LocalDate newExpirationDate = LocalDate.now().plusYears(10);

                CnhUpdateDTO newExpirationDateDTO = new CnhUpdateDTO(
                        null,
                        null,
                        newExpirationDate,
                        null
                );

                DriverUpdateDTO withNewExpirationDate = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        newExpirationDateDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(withNewExpirationDate);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(newExpirationDate, savedValue.getCnh().getCnhExpirationDate());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(withNewExpirationDate), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            void shouldUpdateFirstIssueDateWhenProvided() {
                LocalDate newFirstIssueDate = LocalDate.of(2012, 3, 20);

                CnhUpdateDTO newFirstIssueDateDTO = new CnhUpdateDTO(
                        null,
                        null,
                        null,
                        newFirstIssueDate
                );

                DriverUpdateDTO withNewFirstIssueDate = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        newFirstIssueDateDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(withNewFirstIssueDate);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                assertEquals(newFirstIssueDate, savedValue.getCnh().getCnhFirstIssueDate());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(withNewFirstIssueDate), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }

            @Test
            void shouldKeepCnhDatesWhenTheyAreNull() {
                LocalDate currentExpirationDate = driver.getCnh().getCnhExpirationDate();
                LocalDate currentFirstIssueDate = driver.getCnh().getCnhFirstIssueDate();

                CnhUpdateDTO nullDatesDTO = new CnhUpdateDTO(
                        null,
                        null,
                        null,
                        null
                );

                DriverUpdateDTO withNullDates = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        nullDatesDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.save(driver)).thenReturn(driver);
                when(driverResponseMapper.toDTO(driver)).thenReturn(driverResponseDTO);

                driverService.updateCurrentDriver(withNullDates);

                verify(driverRepository, times(1)).save(driverArgCaptor.capture());
                Driver savedValue = driverArgCaptor.getValue();

                // datas atuais mantidas
                assertEquals(currentExpirationDate, savedValue.getCnh().getCnhExpirationDate());
                assertEquals(currentFirstIssueDate, savedValue.getCnh().getCnhFirstIssueDate());

                // checagem de duplicidade nunca deve ser chamada
                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());

                verify(driverRequestMapper, times(1)).driverUpdateFromDTO(eq(withNullDates), eq(driver));
                verify(driverResponseMapper, times(1)).toDTO(driver);
            }
        }

        @Nested
        @DisplayName("cenários de falha geral no update do motorista atual")
        class failureCases {

            @Test
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.getContext().setAuthentication(null);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> driverService.updateCurrentDriver(driverUpdateDTO));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(driverRepository, userAccountRepository, driverRequestMapper, passwordEncoder, driverResponseMapper);
            }

            @Test
            void shouldThrowEntityNotFoundExceptionWhenDriverNotFound() {
                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> driverService.updateCurrentDriver(driverUpdateDTO));

                assertEquals("Motorista não encontrado pelo email: " + driverEmail, ex.getMessage());

                verify(driverRepository, times(1)).findByEmail(driverEmail);
                verify(driverRepository, never()).save(any());

                verifyNoInteractions(userAccountRepository, driverRequestMapper, passwordEncoder, driverResponseMapper);
            }

            @Test
            void shouldThrowInactiveAccountModificationExceptionWhenAccountIsInactive() {
                driver.setStatus(GeneralStatus.INACTIVE);

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));

                InactiveAccountModificationException ex = assertThrows(InactiveAccountModificationException.class, () -> driverService.updateCurrentDriver(driverUpdateDTO));

                assertEquals("Não é possível modificar dados de uma conta inativa", ex.getMessage());

                verify(driverRepository, times(1)).findByEmail(driverEmail);
                verify(driverRepository, never()).save(any());

                verifyNoInteractions(userAccountRepository, driverRequestMapper, passwordEncoder, driverResponseMapper);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenEmailAlreadyRegistered() {
                String newEmail = driverUpdateDTO.email().toLowerCase(Locale.ROOT);

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(userAccountRepository.existsByEmail(newEmail)).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.updateCurrentDriver(driverUpdateDTO));

                assertEquals("Email já em uso por outro usuário", ex.getMessage());

                // email atual mantido
                assertEquals(driverEmail, driver.getUserAccount().getEmail());

                verify(userAccountRepository, times(1)).existsByEmail(newEmail);
                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, passwordEncoder, driverResponseMapper);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenTelephoneAlreadyRegistered() {
                String newTelephone = "+5575991234567";

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.existsByTelephoneIgnoringTenant(newTelephone)).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.updateCurrentDriver(driverUpdateDTO));

                assertEquals("O telefone informado já está em uso outro por outro usuário.", ex.getMessage());

                // o novo telefone nao deve ter sido persistido
                assertNotEquals(newTelephone, driver.getTelephone());

                verify(driverRepository, times(1)).existsByTelephoneIgnoringTenant(newTelephone);
                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, passwordEncoder, driverResponseMapper);
            }

            @Test
            void shouldThrowDuplicateResourceExceptionWhenCnhNumberAlreadyRegistered() {
                String newCnhNumber = cnhUpdateDTO.cnhNumber();

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
                when(driverRepository.existsByCnhNumberIgnoringTenant(newCnhNumber)).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.updateCurrentDriver(driverUpdateDTO));

                assertEquals("Esse número de CNH já em uso por outro usuário", ex.getMessage());

                // o novo número de cnh nao deve ter sido persistido
                assertNotEquals(newCnhNumber, driver.getCnh().getCnhNumber());

                verify(driverRepository, times(1)).existsByCnhNumberIgnoringTenant(newCnhNumber);
                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, passwordEncoder, driverResponseMapper);
            }

            @Test
            void shouldThrowCnhNotFoundExceptionWhenCnhUpdateIsProvidedButDriverHasNoCnh() {
                driver.setCnh(null);

                DriverUpdateDTO onlyCnhUpdateDTO = new DriverUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        cnhUpdateDTO
                );

                when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));

                CnhNotFoundException ex = assertThrows(CnhNotFoundException.class, () -> driverService.updateCurrentDriver(onlyCnhUpdateDTO));

                assertEquals("Não foi possível atualizar a CNH: os dados da CNH não foram encontrados. Verifique você tem uma CNH cadastrada.", ex.getMessage());

                verify(driverRepository, never()).existsByCnhNumberIgnoringTenant(any());
                verify(driverRepository, never()).save(any());

                verifyNoInteractions(driverRequestMapper, passwordEncoder, driverResponseMapper);
            }
        }

    }

    @Nested
    class updateDriver {

        @Test
        @DisplayName("deve desativar o motorista quando não tem nenhuma viagem agendada ou em progresso")
        void shouldDeactivateDriverWhenNoScheduledOrInProgressTrips() {
            UpdateStatusDTO updateStatusDTO = new UpdateStatusDTO(GeneralStatus.INACTIVE);

            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
            when(driverRepository.save(driver)).thenReturn(driver);

            driverService.updateDriver(updateStatusDTO);

            verify(driverRepository, times(1)).save(driverArgCaptor.capture());
            Driver savedValue = driverArgCaptor.getValue();

            // status deve ter mudado
            assertEquals(GeneralStatus.INACTIVE, savedValue.getStatus());
        }

        @Test
        void shouldActivateDriverWhenCurrentlyInactive() {
            driver.setStatus(GeneralStatus.INACTIVE);

            UpdateStatusDTO updateStatusDTO = new UpdateStatusDTO(GeneralStatus.ACTIVE);

            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
            when(driverRepository.save(driver)).thenReturn(driver);

            driverService.updateDriver(updateStatusDTO);

            verify(driverRepository, times(1)).save(driverArgCaptor.capture());
            Driver savedValue = driverArgCaptor.getValue();

            // status deve ter mudado
            assertEquals(GeneralStatus.ACTIVE, savedValue.getStatus());
        }

        @ParameterizedTest
        @EnumSource(GeneralStatus.class)
        @DisplayName("deve lançar bad request quando o status informado for igual ao atual")
        void shouldThrowDuplicateResourceExceptionWhenStatusIsAlreadyTheSame(GeneralStatus status) {
            driver.setStatus(status);
            
            UpdateStatusDTO updateStatusDTO = new UpdateStatusDTO(status);

            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> driverService.updateDriver(updateStatusDTO));

            assertEquals("Motorista já com o status " + status, ex.getMessage());

            verify(driverRepository, never()).save(any());

            verifyNoInteractions(travelRepository);
        }

        @Test
        void shouldThrowBusinessRuleExceptionWhenDriverHasInProgressTrip() {
            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
            when(travelRepository.existsByDriverIdAndTravelStatusIn(any(), any())).thenReturn(true);

            BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> driverService.updateDriver(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

            assertEquals(BusinessErrorCode.DRIVER_HAS_TRIP_IN_PROGRESS, ex.getErrorCode());
            assertEquals("Motorista possui uma viagem em andamento, não é possível prosseguir.", ex.getMessage());

            verify(driverRepository, never()).save(any());
            verify(travelRepository, times(1)).existsByDriverIdAndTravelStatusIn(any(), any());

        }

        @Test
        void shouldThrowBusinessRuleExceptionWhenDriverHasScheduledTravel() {
            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.of(driver));
            when(travelRepository.existsByDriverIdAndScheduledTrip(any())).thenReturn(true);

            BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> driverService.updateDriver(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

            assertEquals(BusinessErrorCode.DRIVER_HAS_SCHEDULED_TRAVEL, ex.getErrorCode());
            assertEquals("Motorista possui uma viagem agendada, não é possível prosseguir.", ex.getMessage());

            verify(driverRepository, never()).save(any());
            verify(travelRepository, times(1)).existsByDriverIdAndScheduledTrip(any());

        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenDriverNotFound() {
            when(driverRepository.findByEmail(driverEmail)).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> driverService.updateDriver(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

            assertEquals("Motorista não encontrado para o email: " + driverEmail, ex.getMessage());

            verify(driverRepository, times(1)).findByEmail(driverEmail);
            verify(driverRepository, never()).save(any());

            verifyNoInteractions(travelRepository);
        }

        @Test
        void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
            SecurityContextHolder.getContext().setAuthentication(null);

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> driverService.updateDriver(new UpdateStatusDTO(GeneralStatus.INACTIVE)));

            assertEquals("Usuário não autenticado", ex.getMessage());

            verifyNoInteractions(driverRepository, travelRepository);
        }
    }
}
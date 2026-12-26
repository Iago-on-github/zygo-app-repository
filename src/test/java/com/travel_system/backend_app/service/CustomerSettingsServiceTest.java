package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.CustomerSettingsCacheInvalidationEvent;
import com.travel_system.backend_app.events.CustomerTimeZoneCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.CustomerInactiveException;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.CustomerNotificationLogicException;
import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.CustomerRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.request.CustomerContactUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerRegistrationNotificationSettingsDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerSettingsUpdateDTO;
import com.travel_system.backend_app.model.dtos.request.TimeZoneUpdateDTO;
import com.travel_system.backend_app.model.dtos.response.*;
import com.travel_system.backend_app.model.enums.ClientSector;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.model.enums.TravelDirection;
import com.travel_system.backend_app.model.enums.TravelPeriod;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerSettingsServiceTest {

    @BeforeEach
    void setUp() {
        userEmail = "user@gmail.com";
        UUID customerId = UUID.randomUUID();

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(userEmail, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        TenantContext.setCurrentTenant(customerId);

        UserAccount userAccount = new UserAccount();
        userAccount.setId(UUID.randomUUID());
        userAccount.setEmail(userEmail);
        userAccount.setUserAccountType(UserAccountType.ADMINISTRATOR);

        adm = new Administrator();
        adm.setId(UUID.randomUUID());
        adm.setUserAccount(userAccount);
        adm.setName("Carlos");
        adm.setLastName("Silva");
        adm.setTelephone("11987654321");
        adm.setCpf("12345678901");
        adm.setBirthdate(LocalDate.of(1985, 5, 20));
        adm.setJobTitle("Coordenador");
        adm.setStatus(GeneralStatus.ACTIVE);
        adm.assignCustomer(customerId);

        City city = new City();
        city.setId(UUID.randomUUID());
        city.setName("Feira de Santana");

        customer = new Customer();
        customer.setId(customerId);
        customer.setName("Zyggo Transportes");
        customer.setSlug("zyggo-transportes");
        customer.setLegalName("Zyggo Transportes LTDA");
        customer.setCnpj("12345678000199");
        customer.setContactEmail("contato@zyggo.com");
        customer.setContactTelephone("+5511912345678");
        customer.setStatus(GeneralStatus.ACTIVE);
        customer.setCity(city);
        customer.setClientSector(ClientSector.PRIVATE_CLIENT);
        customer.setLogoUrl("customers/zyggo-transportes.png");
        customer.setAddress(new Address(UUID.randomUUID(), "Rua das Flores", 100, "Centro", "Feira de Santana", "44001000", null));
        customer.setPlan(CustomerPlan.LITE);
        customer.setShifts(Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT));
        customer.setOperatingDays(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY));
        customer.setTimeZone("America/Sao_Paulo");

        Address address = customer.getAddress();

        addressResponseDTO = new AddressResponseDTO(
                address.getId(),
                address.getStreet(),
                address.getNumber(),
                address.getNeighborhood(),
                address.getCity(),
                address.getCep(),
                address.getComplement()
        );

        CustomerOperationDataResponseDTO operationDataResponseDTO = new CustomerOperationDataResponseDTO(
                customer.getId(),
                customer.getName(),
                customer.getSlug(),
                customer.getLegalName(),
                customer.getCnpj(),
                customer.getContactEmail(),
                customer.getContactTelephone(),
                customer.getStatus(),
                customer.getCity().getName(),
                customer.getClientSector(),
                "https://cdn.exemplo.com/" + customer.getLogoUrl(),
                addressResponseDTO,
                customer.getPlan(),
                customer.getCreatedAt(),
                customer.getUpdatedAt()
        );

        RouteStop centralStop = new RouteStop();
        centralStop.setId(UUID.randomUUID());
        centralStop.setName("Praça Central");
        centralStop.setDescription("Em frente à prefeitura");
        centralStop.setLatitude(-12.2664);
        centralStop.setLongitude(-38.9663);
        centralStop.assignCustomer(customerId);

        RouteStop terminalStop = new RouteStop();
        terminalStop.setId(UUID.randomUUID());
        terminalStop.setName("Terminal Rodoviário");
        terminalStop.setDescription("Portão 2");
        terminalStop.setLatitude(-12.2580);
        terminalStop.setLongitude(-38.9590);
        terminalStop.assignCustomer(customerId);

        standardRoute = new StandardRoute();
        standardRoute.setId(UUID.randomUUID());
        standardRoute.setRouteName("Rota Universidade");
        standardRoute.setRouteDescription("Centro até o campus universitário");
        standardRoute.setOriginLatitude(-12.2664);
        standardRoute.setOriginLongitude(-38.9663);
        standardRoute.setDestinationLatitude(-12.1990);
        standardRoute.setDestinationLongitude(-38.9710);
        standardRoute.setTravelPeriods(Set.of(TravelPeriod.MORNING, TravelPeriod.NIGHT));
        standardRoute.setStatus(GeneralStatus.ACTIVE);
        standardRoute.assignCustomer(customerId);

        // paradas fora de ordem de propósito: quem ordena por direção e sequência é o service
        standardRoute.setRouteStopAssignments(List.of(
                new RouteStopAssignment(UUID.randomUUID(), standardRoute, terminalStop, TravelDirection.RETURN, 1, false),
                new RouteStopAssignment(UUID.randomUUID(), standardRoute, terminalStop, TravelDirection.OUTBOUND, 2, true),
                new RouteStopAssignment(UUID.randomUUID(), standardRoute, centralStop, TravelDirection.OUTBOUND, 1, false)
        ));

        customerHoliday = new CustomerHoliday(
                UUID.randomUUID(),
                LocalDate.of(2026, 10, 12),
                "Nossa Senhora Aparecida",
                adm.getId()
        );
        customerHoliday.setShifts(Set.of(Shift.MORNING, Shift.AFTERNOON));
        customerHoliday.assignCustomer(customerId);

        customerTerm = new CustomerTerm(
                UUID.randomUUID(),
                "Segundo semestre de 2026",
                LocalDate.of(2026, 7, 27),
                LocalDate.of(2026, 12, 18)
        );
        customerTerm.assignCustomer(customerId);

        CustomerOptionalFunctionalities optionalFunctionalities = new CustomerOptionalFunctionalities(
                customer.isHealthDeclarationRequestEnabled(),
                customer.isRequireResponsibleForMinor(),
                new CustomerRegistrationNotificationSettingsDTO(
                        customer.getRegistrationGracePeriodDays(),
                        customer.getRegistrationRenewalWindowDays(),
                        customer.getRegistrationBlockWarningDays()
                )
        );

        customerSettingsResponseDTO = new CustomerSettingsResponseDTO(
                customer.getShifts(),
                customer.getOperatingDays(),
                customer.getTimeZone(),
                customer.isTimeZoneConfirmed(),
                optionalFunctionalities,
                customer.getRequireResponsibleForMinorSince(),
                operationDataResponseDTO
        );

        customerPlanUsageResponseDTO = new CustomerPlanUsageResponseDTO(2, 4, 28);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.removeCurrentTenant();
    }

    @InjectMocks
    private CustomerSettingsService customerSettingsService;

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private AdministratorRepository administratorRepository;
    @Mock
    private StandardRouteRepository standardRouteRepository;
    @Mock
    private S3StorageService storageService;
    @Mock
    private CustomerHolidayRepository customerHolidayRepository;
    @Mock
    private CustomerTermRepository customerTermRepository;

    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private AdministratorService administratorService;
    @Mock
    private DriverService driverService;
    @Mock
    private StudentService studentService;

    @Mock
    private CustomerRequestMapper customerRequestMapper;
    @Mock
    private CustomerResponseMapper customerResponseMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private Administrator adm;
    private Customer customer;
    private StandardRoute standardRoute;
    private CustomerHoliday customerHoliday;
    private CustomerTerm customerTerm;

    private CustomerSettingsResponseDTO customerSettingsResponseDTO;
    private CustomerPlanUsageResponseDTO customerPlanUsageResponseDTO;

    private AddressResponseDTO addressResponseDTO;

    private String userEmail;

    private ArgumentCaptor<Customer> customerArgCaptor = ArgumentCaptor.forClass(Customer.class);

    @Nested
    class getMyCustomer {

        @Test
        void shouldReturnSettingsOfAdministratorCustomer() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(adm.getCustomerId())).thenReturn(Optional.of(customer));
            when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

            CustomerSettingsResponseDTO result = customerSettingsService.getMyCustomer();

            assertNotNull(result);

            assertSame(customerSettingsResponseDTO, result);

            verify(administratorRepository, times(1)).findByEmail(userEmail);
            verify(customerRepository, times(1)).findById(adm.getCustomerId());
            verify(customerResponseMapper, times(1)).toSettingsDTO(customer);
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenAdministratorNotFound() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerSettingsService.getMyCustomer());
            
            assertEquals("Administrador não encontrado", ex.getMessage());
            
            verifyNoMoreInteractions(administratorRepository);
            
            verifyNoInteractions(customerRepository, customerResponseMapper);
        }

        @Test
        void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(adm.getCustomerId())).thenReturn(Optional.empty());

            CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerSettingsService.getMyCustomer());

            assertEquals("Customer não encontrado", ex.getMessage());

            verifyNoMoreInteractions(administratorRepository, customerRepository);

            verifyNoInteractions(customerResponseMapper);
        }
    }

    @Nested
    class getPlanUsage {

        @Test
        @DisplayName("deve retornar a contagem de cada tipo de perfil do seu respectivo service")
        void shouldReturnCountsFromEachProfileService() {
            UUID customerId = adm.getCustomerId();

            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(administratorService.countAdministratorInThisCustomer(customerId)).thenReturn(2L);
            when(driverService.countDriversInThisCustomer(customerId)).thenReturn(4L);
            when(studentService.countStudentsInThisCustomer(customerId)).thenReturn(28L);

            CustomerPlanResponseDTO result = customerSettingsService.getPlanUsage();

            assertEquals(customer.getPlan(), result.customerPlan());
            assertEquals(customer.getPlan().getMaxAdministrators(), result.maxAdministrators());
            assertEquals(customer.getPlan().getMaxDrivers(), result.maxDrivers());
            assertEquals(customer.getPlan().getMaxStudents(), result.maxStudents());

            assertEquals(customerPlanUsageResponseDTO, result.customerPlanUsageResponse());
        }

        @Test
        @DisplayName("deve retornar o limite disponível de uso do plano")
        void shouldReturnPlanLimitsInUsage() {
            UUID customerId = adm.getCustomerId();

            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
            when(administratorService.countAdministratorInThisCustomer(customerId)).thenReturn(2L);
            when(driverService.countDriversInThisCustomer(customerId)).thenReturn(4L);
            when(studentService.countStudentsInThisCustomer(customerId)).thenReturn(28L);

            CustomerPlanResponseDTO result = customerSettingsService.getPlanUsage();

            assertEquals(customerPlanUsageResponseDTO, result.customerPlanUsageResponse());
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenAdministratorNotFound() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerSettingsService.getMyCustomer());

            assertEquals("Administrador não encontrado", ex.getMessage());

            verifyNoMoreInteractions(administratorRepository);

            verifyNoInteractions(customerRepository, administratorService, driverService, studentService);
        }
    }

    @Nested
    class getCustomerInfo {

        @Nested
        @DisplayName("testa os cenários de método livre para requisições de todos os perfis")
        class successAccessCases {

            @Test
            @DisplayName("deve buscar o customer pelo tenant do contexto, sem depender de um administrator")
            void shouldResolveCustomerFromTenantContext() {
                SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("student@gmail.com", null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertEquals(customer.getName(), result.name());
                assertEquals(customer.getContactEmail(), result.contactEmail());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verifyNoInteractions(administratorRepository);
            }
        }

        @Nested
        @DisplayName("cenários de sucesso para os dados do Customer em si")
        class successCustomerDataCases {

            @Test
            @DisplayName("deve retornar as informações básicas do customer")
            void shouldReturnCustomerBasicInformation() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertEquals(customer.getName(), result.name());
                assertEquals(customer.getCity().getName(), result.cityName());
                assertEquals(customer.getContactEmail(), result.contactEmail());
                assertEquals(customer.getContactTelephone(), result.contactTelephone());
                assertEquals(customer.getShifts(), result.shifts());
                assertEquals(customer.getOperatingDays(), result.operatingDays());
                assertEquals(customer.getTimeZone(), result.timeZone());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
            }

            @Test
            @DisplayName("deve resolver a logo através do service de object storage")
            void shouldResolveLogoThroughStorageService() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));
                when(storageService.getPublicUrl(customer.getLogoUrl())).thenReturn(customer.getLogoUrl());

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertEquals(customer.getLogoUrl(), result.logoUrl());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
                verify(storageService, times(1)).getPublicUrl(customer.getLogoUrl());
            }

            @Test
            @DisplayName("deve retornar o endereço do customer mapeado")
            void shouldMapAddress() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertEquals(addressResponseDTO, result.addressResponse());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
            }

            @Test
            @DisplayName("deve retornar null no lugar do endereço quando o customer não tiver um cadastrado")
            void shouldReturnNullAddressWhenCustomerHasNone() {
                customer.setAddress(null);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertNull(result.addressResponse());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
            }
        }

        @Nested
        @DisplayName("cenários de sucesso para os dados de rotas")
        class successRouteCases {

            @Test
            @DisplayName("deve retornar apenas as rota padrão que estão ativas no sistema")
            void shouldReturnOnlyActiveStandardRoutes() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertNotNull(result);

                assertEquals(standardRoute.getRouteName(), result.routes().getFirst().name());
                assertEquals(standardRoute.getTravelPeriods(), result.routes().getFirst().periods());
                
                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
                verify(standardRouteRepository, times(1)).findAllByStatus(GeneralStatus.ACTIVE);
            }

            @Test
            @DisplayName("deve ordenar os pontos de parada pela direção, em seguida, pela sequência")
            void shouldSortStopsByDirectionThenSequence() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                List<CustomerInfoResponseDTO.RouteStopDTO> stops = result.routes().getFirst().stops();

                assertEquals(3, stops.size());

                // ida primeiro, na ordem da sequência
                assertEquals(TravelDirection.OUTBOUND, stops.get(0).direction());
                assertEquals(1, stops.get(0).sequence());
                assertEquals("Praça Central", stops.get(0).name());

                assertEquals(TravelDirection.OUTBOUND, stops.get(1).direction());
                assertEquals(2, stops.get(1).sequence());
                assertEquals("Terminal Rodoviário", stops.get(1).name());

                // volta depois, mesmo com sequência menor que a última da ida
                assertEquals(TravelDirection.RETURN, stops.get(2).direction());
                assertEquals(1, stops.get(2).sequence());
                assertEquals("Terminal Rodoviário", stops.get(2).name());
            }

            @Test
            @DisplayName("deve mapear todos os campos do ponto de parada")
            void shouldMapStopFields() {
                RouteStopAssignment assignment = standardRoute.getRouteStopAssignments().stream()
                        .filter(RouteStopAssignment::isOptionalSpot)
                        .findFirst().orElseThrow();
                RouteStop routeStop = assignment.getRouteStop();

                standardRoute.setRouteStopAssignments(List.of(assignment));

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(LocalDate.of(2026, 10, 5));
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.RouteStopDTO stop = result.routes().getFirst().stops().getFirst();

                // dados do ponto de parada
                assertEquals(routeStop.getName(), stop.name());
                assertEquals(routeStop.getDescription(), stop.description());
                assertEquals(routeStop.getLatitude(), stop.latitude());
                assertEquals(routeStop.getLongitude(), stop.longitude());

                // dados do vínculo do ponto com a rota
                assertEquals(assignment.getTravelDirection(), stop.direction());
                assertEquals(assignment.getSequence(), stop.sequence());
                assertTrue(stop.optional());
            }
        }

        @Nested
        @DisplayName("cenários de sucesso para os dados de calandário")
        class successCalendarCases {

            @Test
            @DisplayName("deve montar a query de feriados para os próximos 30 dias")
            void shouldQueryHolidaysForNextThirtyDays() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertEquals(customerHoliday.getDate(), result.upcomingHolidays().getFirst().date());
                assertEquals(customerHoliday.getShifts(), result.upcomingHolidays().getFirst().shifts());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
                verify(standardRouteRepository, times(1)).findAllByStatus(GeneralStatus.ACTIVE);
                verify(customerHolidayRepository, times(1)).findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30));
            }

            @Test
            @DisplayName("deve retornar os próximos feriados mapeados")
            void shouldMapUpcomingHolidays() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                // feriado sem turnos: vale para o dia inteiro
                CustomerHoliday fullDayHoliday = new CustomerHoliday(UUID.randomUUID(), LocalDate.of(2026, 11, 2), "Finados", adm.getId());

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday, fullDayHoliday));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertEquals(2, result.upcomingHolidays().size());

                CustomerInfoResponseDTO.HolidayDTO first = result.upcomingHolidays().get(0);
                assertEquals(customerHoliday.getDate(), first.date());
                assertEquals(customerHoliday.getDescription(), first.description());
                assertEquals(customerHoliday.getShifts(), first.shifts());

                CustomerInfoResponseDTO.HolidayDTO second = result.upcomingHolidays().get(1);
                assertEquals(fullDayHoliday.getDate(), second.date());
                assertEquals(fullDayHoliday.getDescription(), second.description());
                assertTrue(second.shifts().isEmpty());
            }

            @Test
            @DisplayName("deve retornar o período letivo atual mapeado")
            void shouldReturnCurrentTerm() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.of(customerTerm));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertNotNull(result.currentTerm());
                assertEquals(customerTerm.getName(), result.currentTerm().name());
                assertEquals(customerTerm.getStartTerm(), result.currentTerm().startTerm());
                assertEquals(customerTerm.getEndTerm(), result.currentTerm().endTerm());

                verify(customerTermRepository, times(1)).findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today);
            }

            @Test
            @DisplayName("deve retornar o período como null e o dia sem operação quando não houver período letivo atual")
            void shouldReturnNullTermWhenThereIsNoCurrentTerm() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.empty());

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                assertNull(result.currentTerm());

                assertEquals(today, result.today().date());
                assertFalse(result.today().operating());
                assertEquals("Fora do período letivo", result.today().reason());

                verify(customerTermRepository, times(1)).findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today);
            }
        }

        @Nested
        @DisplayName("cenários do status da operação, onde todos a data do status deve vir de today()")
        class successOperationStatusCases {

            @Test
            @DisplayName("não deve operar quando não houver período letivo")
            void shouldNotOperateWhenThereIsNoCurrentTerm() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.empty());

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertFalse(operationStatusResult.operating());
                assertEquals("Fora do período letivo", operationStatusResult.reason());

                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerTimeService, times(2)).today();
                verify(standardRouteRepository, times(1)).findAllByStatus(GeneralStatus.ACTIVE);
                verify(customerHolidayRepository, times(1)).findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30));
                verify(customerTermRepository, times(1)).findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today);
            }

            @Test
            void shouldNotOperateWhenTodayIsNotAnOperatingDay() {
                LocalDate today = LocalDate.of(2026, 10, 4); // domingo

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.of(customerTerm));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertFalse(operationStatusResult.operating());

                assertEquals("Sem transporte neste dia da semana", operationStatusResult.reason());
            }

            @Test
            void shouldNotOperateWhenTodayIsFullDayHoliday() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                customerHoliday.setShifts(Set.of()); // sem turnos
                customerHoliday.setDate(today);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.of(customerTerm));


                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertFalse(operationStatusResult.operating());

                assertEquals(customerHoliday.getDescription(), operationStatusResult.reason());
            }

            @Test
            void shouldOperateWithWarningWhenTodayIsPartialHoliday() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                customerHoliday.setShifts(Set.of(Shift.MORNING, Shift.AFTERNOON));
                customerHoliday.setDate(today);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.of(customerTerm));


                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertTrue(operationStatusResult.operating());

                assertEquals("Sem transporte nos turnos " + customerHoliday.getShifts() + ": " + customerHoliday.getDescription(), operationStatusResult.reason());
            }

            @Test
            void shouldOperateNormallyWhenHolidayIsNotToday() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                customerHoliday.setDate(today.plusDays(10)); // feritado apenas daqui a 10d

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.of(customerTerm));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertTrue(operationStatusResult.operating());

                assertNull(operationStatusResult.reason());
            }

            @Test
            void shouldOperateNormallyOnRegularDay() {
                LocalDate today = LocalDate.of(2026, 10, 5); // segunda-feira, dentro do período letivo

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of()); // sem feriados
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.of(customerTerm));

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertTrue(operationStatusResult.operating());

                assertNull(operationStatusResult.reason());
                assertTrue(result.upcomingHolidays().isEmpty());
            }

            @Test
            void shouldPrioritizeOutOfTermOverHoliday() {
                LocalDate today = LocalDate.of(2026, 10, 5);

                // seta o feriado para hoje, em todos os turnos
                customerHoliday.setShifts(Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT));
                customerHoliday.setDate(today);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today()).thenReturn(today);
                when(standardRouteRepository.findAllByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(standardRoute));
                when(customerHolidayRepository.findAllByDateBetweenOrderByDateAsc(today, today.plusDays(30)))
                        .thenReturn(List.of(customerHoliday));
                when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(today, today)).thenReturn(Optional.empty());

                CustomerInfoResponseDTO result = customerSettingsService.getCustomerInfo();

                CustomerInfoResponseDTO.OperatingStatusDTO operationStatusResult = result.today();

                assertEquals(today, operationStatusResult.date());
                assertFalse(operationStatusResult.operating());

                assertEquals("Fora do período letivo", operationStatusResult.reason());
            }
        }

        @Nested
        @DisplayName("cenários de erro gerais")
        class failureCases {

            @Test
            void shouldThrowIllegalStateExceptionWhenTenantIsNull() {
                TenantContext.setCurrentTenant(null);

                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> customerSettingsService.getCustomerInfo());
                
                assertEquals("Usuário sem Customer vinculado", ex.getMessage());
                
                verifyNoInteractions(customerRepository, standardRouteRepository, customerHolidayRepository, customerTermRepository, storageService);
            
            }

            @Test
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerSettingsService.getCustomerInfo());

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);
                
                verifyNoInteractions(standardRouteRepository, customerHolidayRepository, customerTermRepository, storageService);

            }

            @Test
            void shouldThrowCustomerInactiveExceptionWhenCustomerIsInactive() {
                customer.setStatus(GeneralStatus.INACTIVE);

                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                CustomerInactiveException ex = assertThrows(CustomerInactiveException.class, () -> customerSettingsService.getCustomerInfo());

                assertEquals("Não é possível realizar essa operação pois o customer está inativo no sistema", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(standardRouteRepository, customerHolidayRepository, customerTermRepository, storageService);
            }
        }
    }

    @Nested
    class updateTimeZone {

        @Test
        @DisplayName("deve atualzar o tmezone e marcar como confirmado na entidade")
        void shouldUpdateTimeZoneAndMarkAsConfirmed() {
            TimeZoneUpdateDTO dto = new TimeZoneUpdateDTO("America/Bahia");

            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

            customerSettingsService.updateTimeZone(dto);

            assertEquals(customer.getTimeZone(), dto.timeZone());
            assertTrue(customer.isTimeZoneConfirmed());

        }

        @Test
        void shouldPublishTimeZoneCacheInvalidationEvent() {
            TimeZoneUpdateDTO dto = new TimeZoneUpdateDTO("America/Bahia");

            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

            customerSettingsService.updateTimeZone(dto);

            ArgumentCaptor<CustomerTimeZoneCacheInvalidationEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerTimeZoneCacheInvalidationEvent.class);

            verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
            CustomerTimeZoneCacheInvalidationEvent eventArgCaptorValue = eventArgCaptor.getValue();

            assertEquals(customer.getId(), eventArgCaptorValue.customerId());

        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenAdministratorNotFound() {
            TimeZoneUpdateDTO dto = new TimeZoneUpdateDTO("America/Bahia");

            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerSettingsService.updateTimeZone(dto));

            assertEquals("Administrador não encontrado", ex.getMessage());

            verifyNoMoreInteractions(administratorRepository);

            verifyNoInteractions(customerRepository, eventPublisher);
        }
    }
    
    @Nested
    class updateMyContact {
        private CustomerContactUpdateDTO customerContactUpdateDTO;

        @BeforeEach
        void setUp() {
            customerContactUpdateDTO = new CustomerContactUpdateDTO("new@email.com", "75983817395");
        }

        @Nested
        class successCases {

            @Test
            void shouldUpdateContactWhenEmailAndTelephoneAreNotRegistered() {
                String normalizeTelephone = "+5575983817395";

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactEmailIgnoringTenant(customerContactUpdateDTO.contactEmail()))
                        .thenReturn(false);
                when(customerRepository.existsByContactTelephoneIgnoringTenant(normalizeTelephone))
                        .thenReturn(false);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMyContact(customerContactUpdateDTO);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals("new@email.com", savedValue.getContactEmail());
                assertEquals(normalizeTelephone, savedValue.getContactTelephone());

                verify(customerRepository, times(1)).existsByContactEmailIgnoringTenant(customerContactUpdateDTO.contactEmail());
                verify(customerRepository, times(1)).existsByContactTelephoneIgnoringTenant(normalizeTelephone);
            }

            @Test
            void shouldLowercaseEmailBeforeCheckingAndSaving() {
                CustomerContactUpdateDTO dto = new CustomerContactUpdateDTO("NEW@Email.COM", null);
                String normalizedEmail = "new@email.com";

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactEmailIgnoringTenant(normalizedEmail)).thenReturn(false);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                customerSettingsService.updateMyContact(dto);

                // a checagem de duplicidade deve receber o email já em minúsculo
                verify(customerRepository, times(1)).existsByContactEmailIgnoringTenant(normalizedEmail);
                verify(customerRepository, never()).existsByContactEmailIgnoringTenant(dto.contactEmail());

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());

                assertEquals(normalizedEmail, customerArgCaptor.getValue().getContactEmail());
            }

            @Test
            void shouldNormalizeTelephoneBeforeCheckingAndSaving() {
                CustomerContactUpdateDTO dto = new CustomerContactUpdateDTO(null, "(75) 98381-7395");
                String normalizedTelephone = "+5575983817395";

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                customerSettingsService.updateMyContact(dto);

                verify(customerRepository, times(1)).existsByContactTelephoneIgnoringTenant(normalizedTelephone);
                verify(customerRepository, never()).existsByContactTelephoneIgnoringTenant(dto.contactTelephone());

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());

                assertEquals(normalizedTelephone, customerArgCaptor.getValue().getContactTelephone());
            }

            @Test
            void shouldNotCheckEmailDuplicityWhenNormalizedEmailIsSameAsCurrent() {
                // mesmo email atual do customer, mudando apenas as maiúsculas
                CustomerContactUpdateDTO dto = new CustomerContactUpdateDTO("CONTATO@Zyggo.com", null);

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                customerSettingsService.updateMyContact(dto);

                verify(customerRepository, never()).existsByContactEmailIgnoringTenant(any());

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());

                assertEquals("contato@zyggo.com", customerArgCaptor.getValue().getContactEmail());
            }

            @Test
            void shouldNotCheckTelephoneDuplicityWhenNormalizedTelephoneIsSameAsCurrent() {
                // mesmo telefone atual do customer, mas sem o +55
                CustomerContactUpdateDTO dto = new CustomerContactUpdateDTO(null, "11912345678");

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                customerSettingsService.updateMyContact(dto);

                verify(customerRepository, never()).existsByContactTelephoneIgnoringTenant(any());

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());

                assertEquals("+5511912345678", customerArgCaptor.getValue().getContactTelephone());
            }

            @ParameterizedTest
            @NullAndEmptySource
            @ValueSource(strings = "   ")
            void shouldKeepCurrentContactWhenEmailAndTelephoneAreNullOrBlank(String contact) {
                CustomerContactUpdateDTO dto = new CustomerContactUpdateDTO(contact, contact);

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                customerSettingsService.updateMyContact(dto);

                verify(customerRepository, never()).existsByContactEmailIgnoringTenant(any());
                verify(customerRepository, never()).existsByContactTelephoneIgnoringTenant(any());

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals("contato@zyggo.com", savedValue.getContactEmail());
                assertEquals("+5511912345678", savedValue.getContactTelephone());
            }
        }

        @Test
        void shouldThrowDuplicateResourceExceptionWhenEmailIsInUse() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
            when(customerRepository.existsByContactEmailIgnoringTenant(customerContactUpdateDTO.contactEmail()))
                    .thenReturn(true);

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerSettingsService.updateMyContact(customerContactUpdateDTO));

            assertEquals("Esse email já está em uso no sistema", ex.getMessage());

            verifyNoMoreInteractions(administratorRepository, customerRepository, customerResponseMapper);
       
        }

        @Test
        void shouldThrowDuplicateResourceExceptionWhenTelephoneIsInUse() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
            when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
            when(customerRepository.existsByContactEmailIgnoringTenant(customerContactUpdateDTO.contactEmail()))
                    .thenReturn(false);
            when(customerRepository.existsByContactTelephoneIgnoringTenant("+5575983817395"))
                    .thenReturn(true);

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerSettingsService.updateMyContact(customerContactUpdateDTO));

            assertEquals("Esse telefone já está em uso no sistema", ex.getMessage());

            verifyNoMoreInteractions(administratorRepository, customerRepository, customerResponseMapper);

        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenAdministratorNotFound() {
            when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerSettingsService.updateMyContact(customerContactUpdateDTO));

            assertEquals("Administrador não encontrado", ex.getMessage());

            verifyNoMoreInteractions(administratorRepository);

            verifyNoInteractions(customerRepository, customerResponseMapper);
        }
    }

    @Nested
    class updateMySettings {
        private CustomerSettingsUpdateDTO dto;

        @BeforeEach
        void setUp() {
            dto = new CustomerSettingsUpdateDTO(
                    Set.of(),
                    Set.of(),
                    new CustomerOptionalFunctionalities(
                            true,
                            false,
                            new CustomerRegistrationNotificationSettingsDTO(45, 20, 10)
                    )
            );
        }

        @Nested
        class healthDeclarationSettingsCases {

            @ParameterizedTest
            @ValueSource(booleans = {true, false})
            void shouldUpdateHealthDeclarationWhenProvided(boolean healthDeclarationRequestEnabled) {
                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                healthDeclarationRequestEnabled,
                                false,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(healthDeclarationRequestEnabled, savedValue.isHealthDeclarationRequestEnabled());

                verify(customerRequestMapper, times(1)).updateSettingsFromDTO(dto, customer);
            }

            @Test
            void shouldKeepHealthDeclarationWhenNull() {
                customer.setHealthDeclarationRequestEnabled(true);

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(Shift.MORNING, Shift.NIGHT),
                        Set.of(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                        new CustomerOptionalFunctionalities(
                                null,
                                false,
                                new CustomerRegistrationNotificationSettingsDTO(45, 20, 10)
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                // deve manter como true
                assertTrue(savedValue.isHealthDeclarationRequestEnabled());

                verify(customerRequestMapper, times(1)).updateSettingsFromDTO(dto, customer);
            }
        }

        @Nested
        class requireResponsibleForMinorStudentsCases {

            @Test
            @DisplayName("deve ativar a configuração e setar a data de ativação como today")
            void shouldEnableAndSetSinceDateWhenTurningOn() {
                customer.setRequireResponsibleForMinor(false);

                LocalDate now = LocalDate.now();
                boolean enableRequireResponsibleForMinor = true;

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                true,
                                enableRequireResponsibleForMinor,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                when(customerTimeService.today(getCurrentTenant())).thenReturn(now);
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertTrue(savedValue.isRequireResponsibleForMinor());
                assertEquals(now, savedValue.getRequireResponsibleForMinorSince());

                verify(customerTimeService, times(1)).today(getCurrentTenant());
            }

            @Test
            @DisplayName("não deve resetar a data de desde quando é requisitado o responsável quando a confguração já estiver ativa")
            void shouldNotResetSinceDateWhenAlreadyEnabled() {
                LocalDate requireResponsibleSince = LocalDate.now().minusDays(5);

                customer.setRequireResponsibleForMinor(true);
                customer.setRequireResponsibleForMinorSince(requireResponsibleSince);

                LocalDate now = LocalDate.now();
                boolean enableRequireResponsibleForMinor = true;

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                true,
                                enableRequireResponsibleForMinor,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertTrue(savedValue.isRequireResponsibleForMinor());
                assertEquals(requireResponsibleSince, savedValue.getRequireResponsibleForMinorSince());

            }

            @Test
            @DisplayName("deve desativar a configuração e limpar o campo de data quando a configuração for desligada")
            void shouldDisableAndClearSinceDateWhenTurningOff() {
                LocalDate requireResponsibleSince = LocalDate.now().minusDays(5);
                customer.setRequireResponsibleForMinor(true);
                customer.setRequireResponsibleForMinorSince(requireResponsibleSince);

                boolean enableRequireResponsibleForMinor = false;

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                true,
                                enableRequireResponsibleForMinor,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertFalse(savedValue.isRequireResponsibleForMinor());
                assertNull(savedValue.getRequireResponsibleForMinorSince());
            }

            @Test
            void shouldKeepDisabledWhenAlreadyDisabled() {
                customer.setRequireResponsibleForMinor(false);
                customer.setRequireResponsibleForMinorSince(null);

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                true,
                                false,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertFalse(savedValue.isRequireResponsibleForMinor());
                assertNull(savedValue.getRequireResponsibleForMinorSince());

                verifyNoInteractions(customerTimeService);
            }

            @Test
            void shouldKeepRequireResponsibleWhenNull() {
                LocalDate requireResponsibleSince = LocalDate.now().minusDays(5);

                customer.setRequireResponsibleForMinor(true);
                customer.setRequireResponsibleForMinorSince(requireResponsibleSince);

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                true,
                                null,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                // deve manter a configuração ativa e a data original
                assertTrue(savedValue.isRequireResponsibleForMinor());
                assertEquals(requireResponsibleSince, savedValue.getRequireResponsibleForMinorSince());

                verifyNoInteractions(customerTimeService);
            }
        }

        @Nested
        class registrationNotificationSettingsCases {

            @Test
            @DisplayName("deve atualizar os campos de notificações de matrícula")
            void shouldUpdateRegistrationNotificationSettings() {
                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                CustomerRegistrationNotificationSettingsDTO registrationNotificationSettingsDTO = dto.customerOptionalFunctionalities().registrationNotificationSettings();

                assertEquals(registrationNotificationSettingsDTO.registrationBlockWarningDays(), savedValue.getRegistrationBlockWarningDays());
                assertEquals(registrationNotificationSettingsDTO.registrationRenewalWindowDays(), savedValue.getRegistrationRenewalWindowDays());
                assertEquals(registrationNotificationSettingsDTO.registrationGracePeriodDays(), savedValue.getRegistrationGracePeriodDays());
            }

            @Test
            void shouldAcceptWarningDaysOneBelowGracePeriod() {
                int gracePeriodDays = 10;
                int blockWarningDays = gracePeriodDays - 1; // maior valor permitido para o aviso

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                null,
                                null,
                                new CustomerRegistrationNotificationSettingsDTO(gracePeriodDays, 20, blockWarningDays)
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(blockWarningDays, savedValue.getRegistrationBlockWarningDays());
                assertEquals(20, savedValue.getRegistrationRenewalWindowDays());
                assertEquals(gracePeriodDays, savedValue.getRegistrationGracePeriodDays());
            }

            @Test
            void shouldKeepRegistrationSettingsWhenNull() {
                // valores diferentes dos padrões da entidade
                customer.setRegistrationGracePeriodDays(60);
                customer.setRegistrationRenewalWindowDays(25);
                customer.setRegistrationBlockWarningDays(15);

                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                true,
                                false,
                                null
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(60, savedValue.getRegistrationGracePeriodDays());
                assertEquals(25, savedValue.getRegistrationRenewalWindowDays());
                assertEquals(15, savedValue.getRegistrationBlockWarningDays());
            }
        }

        @Nested
        class generalSuccessCases {

            @Test
            @DisplayName("deve pular as funcionaldiades opcionais quando o DTO é null")
            void shouldSkipOptionalFunctionalitiesWhenNull() {
                LocalDate requireResponsibleSince = LocalDate.now().minusDays(5);

                customer.setHealthDeclarationRequestEnabled(true);
                customer.setRequireResponsibleForMinor(true);
                customer.setRequireResponsibleForMinorSince(requireResponsibleSince);
                customer.setRegistrationGracePeriodDays(60);
                customer.setRegistrationRenewalWindowDays(25);
                customer.setRegistrationBlockWarningDays(15);

                dto = new CustomerSettingsUpdateDTO(Set.of(), Set.of(), null);

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertTrue(savedValue.isHealthDeclarationRequestEnabled());
                assertTrue(savedValue.isRequireResponsibleForMinor());
                assertEquals(requireResponsibleSince, savedValue.getRequireResponsibleForMinorSince());
                assertEquals(60, savedValue.getRegistrationGracePeriodDays());
                assertEquals(25, savedValue.getRegistrationRenewalWindowDays());
                assertEquals(15, savedValue.getRegistrationBlockWarningDays());

                verify(administratorRepository, times(1)).findByEmail(userEmail);
                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerRequestMapper, times(1)).updateSettingsFromDTO(dto, customer);
                verify(customerResponseMapper, times(1)).toSettingsDTO(customer);
            }

            @Test
            void shouldApplyMapperSaveAndPublishEvent() {
                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateSettingsFromDTO(dto, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toSettingsDTO(customer)).thenReturn(customerSettingsResponseDTO);

                CustomerSettingsResponseDTO result = customerSettingsService.updateMySettings(dto);

                assertNotNull(result);

                verify(administratorRepository, times(1)).findByEmail(userEmail);
                verify(customerRepository, times(1)).findById(getCurrentTenant());
                verify(customerRequestMapper, times(1)).updateSettingsFromDTO(dto, customer);
                verify(customerResponseMapper, times(1)).toSettingsDTO(customer);
                verify(customerRepository, times(1)).save(customer);

                ArgumentCaptor<CustomerSettingsCacheInvalidationEvent> eventArgumentCaptor = ArgumentCaptor.forClass(CustomerSettingsCacheInvalidationEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgumentCaptor.capture());

                assertEquals(customer.getId(), eventArgumentCaptor.getValue().customerId());
            }
        }

        @Nested
        class failureCases {

            @Test
            void shouldThrowCustomerNotificationLogicExceptionWhenWarningEqualsGracePeriod() {
                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                null,
                                null,
                                new CustomerRegistrationNotificationSettingsDTO(10, 20, 10)
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                CustomerNotificationLogicException ex = assertThrows(CustomerNotificationLogicException.class, () -> customerSettingsService.updateMySettings(dto));

                assertEquals("O aviso de bloqueio precisa ser menor do que o aviso de carência", ex.getMessage());

                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper, eventPublisher);
            }

            @Test
            void shouldThrowCustomerNotificationLogicExceptionWhenWarningExceedsGracePeriod() {
                dto = new CustomerSettingsUpdateDTO(
                        Set.of(),
                        Set.of(),
                        new CustomerOptionalFunctionalities(
                                null,
                                null,
                                new CustomerRegistrationNotificationSettingsDTO(10, 20, 11)
                        )
                );

                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.of(adm));
                when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));

                CustomerNotificationLogicException ex = assertThrows(CustomerNotificationLogicException.class, () -> customerSettingsService.updateMySettings(dto));

                assertEquals("O aviso de bloqueio precisa ser menor do que o aviso de carência", ex.getMessage());

                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper, eventPublisher);
            }

            @Test
            void shouldThrowAccessDeniedExceptionWhenAdministratorNotFound() {
                when(administratorRepository.findByEmail(userEmail)).thenReturn(Optional.empty());

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerSettingsService.updateMySettings(dto));

                assertEquals("Administrador não encontrado", ex.getMessage());

                verifyNoMoreInteractions(administratorRepository);

                verifyNoInteractions(customerRepository, customerRequestMapper, customerResponseMapper, eventPublisher);
            }
        }
    }
}

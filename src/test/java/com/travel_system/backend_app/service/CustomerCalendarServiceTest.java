package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.CustomerTermCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.CustomerHolidayRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.CustomerTermRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerHolidayResponseMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerTermResponseMapper;
import com.travel_system.backend_app.model.*;
import com.travel_system.backend_app.model.dtos.request.*;
import com.travel_system.backend_app.model.dtos.response.CustomerHolidayResponseDTO;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.repository.AdministratorRepository;
import com.travel_system.backend_app.repository.CustomerHolidayRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.CustomerTermRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cglib.core.Local;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Stream;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerCalendarServiceTest {

    @BeforeEach
    void setUp() {
        customerHoliday = new CustomerHoliday(
                UUID.randomUUID(),
                LocalDate.of(2026, 11, 2),
                "Feriado de Finados",
                UUID.randomUUID()
        );
        customerHoliday.setShifts(Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT));

        UserAccount userAccount = new UserAccount();
        userAccount.setId(UUID.randomUUID());
        userAccount.setEmail(admEmail);

        administrator = new Administrator();
        administrator.setId(UUID.randomUUID());
        administrator.setUserAccount(userAccount);
        administrator.setName("Carlos");
        administrator.setLastName("Silva");
        administrator.setTelephone("11987654321");
        administrator.setCpf("12345678901");
        administrator.setBirthdate(LocalDate.of(1985, 5, 20));
        administrator.setJobTitle("Coordenador");
        administrator.setStatus(GeneralStatus.ACTIVE);

        customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setName("Zyggo Transportes");
        customer.setSlug("zyggo-transportes");
        customer.setLegalName("Zyggo Transportes LTDA");
        customer.setCnpj("12345678000199");
        customer.setContactEmail("contato@zyggo.com");
        customer.setContactTelephone("11912345678");
        customer.setStatus(GeneralStatus.ACTIVE);
        customer.setTimeZone("America/Sao_Paulo");

        customerTerm = new CustomerTerm(
                UUID.randomUUID(),
                "Segundo semestre de 2026",
                LocalDate.of(2026, 2, 1),
                LocalDate.of(2026, 12, 31)
        );
        customerTerm.assignCustomer(customer.getId());

        customerHolidayResponseDTO = new CustomerHolidayResponseDTO(
                customerHoliday.getId(),
                customerHoliday.getDate(),
                customerHoliday.getDescription(),
                customerHoliday.getCreatedBy(),
                customerHoliday.getShifts()
        );

        customerCalendarRequestDTO = new CustomerCalendarRequestDTO(
                customerHoliday.getDate(),
                customerHoliday.getDescription(),
                customerHoliday.getShifts()
        );

        customerCalendarUpdateDTO = new CustomerCalendarUpdateDTO("Feriado de Natal", Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT));

        customerTermResponseDTO = new CustomerTermResponseDTO(
                customerTerm.getId(),
                customerTerm.getName(),
                customerTerm.getStartTerm().toString(),
                customerTerm.getEndTerm().toString()
        );

        customerTermRequestDTO = new CustomerTermRequestDTO(
                customerTerm.getName(),
                customerTerm.getStartTerm(),
                customerTerm.getEndTerm()
        );

        TenantContext.setCurrentTenant(customer.getId());
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.removeCurrentTenant();

    }

    @InjectMocks
    private CustomerCalendarService customerCalendarService;

    @Mock
    private AdministratorRepository administratorRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private CustomerTermRepository customerTermRepository;
    @Mock
    private CustomerHolidayRepository customerHolidayRepository;

    @Mock
    private CustomerTimeService customerTimeService;

    @Mock
    private CustomerHolidayRequestMapper customerHolidayRequestMapper;
    @Mock
    private CustomerHolidayResponseMapper customerHolidayResponseMapper;

    @Mock
    private CustomerTermRequestMapper customerTermRequestMapper;
    @Mock
    private CustomerTermResponseMapper customerTermResponseMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private CustomerHoliday customerHoliday;
    private Administrator administrator;
    private Customer customer;
    private CustomerTerm customerTerm;

    private CustomerHolidayResponseDTO customerHolidayResponseDTO;
    private CustomerCalendarRequestDTO customerCalendarRequestDTO;
    private CustomerCalendarUpdateDTO customerCalendarUpdateDTO;

    private CustomerTermRequestDTO customerTermRequestDTO;
    private CustomerTermResponseDTO customerTermResponseDTO;

    private String admEmail = "adm@gmail.com";

    private ArgumentCaptor<CustomerHoliday> chArgCaptor = ArgumentCaptor.forClass(CustomerHoliday.class);
    private ArgumentCaptor<CustomerTerm> ctArgCaptor = ArgumentCaptor.forClass(CustomerTerm.class);

    @Nested
    class getAllCustomerHolidays {
        
        @Nested
        class successCases {

            @Test
            @DisplayName("deve fazer a query com o período concedido e devolver o resultado mapeado")
            void shouldQueryWithGivenPeriodAndMapResults() {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                LocalDate dateFrom = LocalDate.of(2026, 10, 3);
                LocalDate dateTo = LocalDate.of(2026, 12, 3);
                Set<Shift> shifts = Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT);

                when(customerHolidayRepository.findAllByPeriod(dateFrom, dateTo, true, shifts, pageable))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, shifts, pageable);

                assertNotNull(result);

                // page result
                assertEquals(2, result.getTotalPages());
                assertEquals(20, result.getTotalElements());

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(dateFrom, dateTo, true, shifts, pageable);
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
            }

            @Test
            @DisplayName("deve aplicar o filtro de turnos quando forem informados")
            void shouldFilterByShiftsWhenShiftsAreProvided() {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                LocalDate dateFrom = LocalDate.of(2026, 10, 3);
                LocalDate dateTo = LocalDate.of(2026, 12, 3);
                Set<Shift> shifts = Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT);

                when(customerHolidayRepository.findAllByPeriod(dateFrom, dateTo, true, shifts, pageable))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, shifts, pageable);

                assertNotNull(result);

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());
                assertEquals(customerHoliday.getShifts(), contentResult.shifts());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(dateFrom, dateTo, true, shifts, pageable);
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
            }

            @ParameterizedTest
            @NullAndEmptySource
            void shouldNotFilterByShiftsWhenShiftsAreNullOrEmpty(Set<Shift> shifts) {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                LocalDate dateFrom = LocalDate.of(2026, 10, 3);
                LocalDate dateTo = LocalDate.of(2026, 12, 3);

                when(customerHolidayRepository.findAllByPeriod(dateFrom, dateTo, false, EnumSet.allOf(Shift.class), pageable))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, shifts, pageable);

                assertNotNull(result);

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());
                assertEquals(customerHoliday.getShifts(), contentResult.shifts());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(dateFrom, dateTo, false, EnumSet.allOf(Shift.class), pageable);
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
            }

            @Test
            @DisplayName("deve pular as validações de data quando apenas uma delas é informada")
            void shouldSkipRangeValidationWhenOnlyOneDateIsProvided() {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                LocalDate dateFrom = LocalDate.of(2026, 10, 3);
                Set<Shift> shifts = Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT);

                when(customerHolidayRepository.findAllByPeriod(eq(dateFrom), isNull(), eq(true), eq(shifts), eq(pageable)))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = assertDoesNotThrow(() ->
                        customerCalendarService.getAllCustomerHolidays(dateFrom, null, shifts, pageable));

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(eq(dateFrom), isNull(), eq(true), eq(shifts), eq(pageable));
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
            }

            @Test
            @DisplayName("deve monatar a query sem nenhuma data quando elas não são informadas")
            void shouldQueryWithoutDatesWhenNoneAreProvided() {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                Set<Shift> shifts = Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT);

                when(customerHolidayRepository.findAllByPeriod(isNull(), isNull(), eq(true), eq(shifts), eq(pageable)))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = assertDoesNotThrow(() ->
                        customerCalendarService.getAllCustomerHolidays(null, null, shifts, pageable));

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(isNull(), isNull(), eq(true), eq(shifts), eq(pageable));
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
            }

            @Test
            @DisplayName("deve aceitar data inicial e final no mesmo dia")
            void shouldAcceptSameDayRange() {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                LocalDate dateFrom = customerHoliday.getDate();
                LocalDate dateTo = customerHoliday.getDate();
                Set<Shift> shifts = Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT);

                when(customerHolidayRepository.findAllByPeriod(dateFrom, dateTo, true, shifts, pageable))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, shifts, pageable);

                assertNotNull(result);

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(dateFrom, dateTo, true, shifts, pageable);
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);

            }

            @Test
            @DisplayName("deve aceitar a data inicial e final no mesmo dia/mes, com um ano de diferença")
            void shouldAcceptRangeOfExactlyOneYear() {
                PageRequest pageable = PageRequest.of(0, 15);
                PageImpl<CustomerHoliday> pageMock = new PageImpl<>(List.of(customerHoliday), pageable, 20);

                LocalDate dateFrom = customerHoliday.getDate();
                LocalDate dateTo = customerHoliday.getDate().plusYears(1);
                Set<Shift> shifts = Set.of(Shift.MORNING, Shift.AFTERNOON, Shift.NIGHT);

                when(customerHolidayRepository.findAllByPeriod(dateFrom, dateTo, true, shifts, pageable))
                        .thenReturn(pageMock);
                when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

                Page<CustomerHolidayResponseDTO> result = customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, shifts, pageable);

                assertNotNull(result);

                // content
                CustomerHolidayResponseDTO contentResult = result.getContent().getFirst();

                assertEquals(customerHoliday.getId(), contentResult.id());

                verify(customerHolidayRepository, times(1)).findAllByPeriod(dateFrom, dateTo, true, shifts, pageable);
                verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);

            }
        }

        @Test
        @DisplayName("deve lançar exception quando o dateFrom informado seja depois do dateTo")
        void shouldThrowDomainValidationExceptionWhenDateFromIsAfterDateTo() {
            PageRequest pageable = PageRequest.of(0, 15);

            LocalDate dateFrom = LocalDate.of(2026, 12, 3);
            LocalDate dateTo = LocalDate.of(2026, 10, 3);

            DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, Set.of(), pageable));

            assertEquals("A data inicial deve ser anterior à data final", ex.getMessage());

            verifyNoInteractions(customerHolidayRepository, customerHolidayResponseMapper);
        }

        @Test
        @DisplayName("deve lançar exception quando o intervalo entre as datas é maior que um ano")
        void shouldThrowDomainValidationExceptionWhenRangeExceedsOneYear() {
            PageRequest pageable = PageRequest.of(0, 15);

            LocalDate dateFrom = LocalDate.of(2026, 9, 3);
            LocalDate dateTo = LocalDate.of(2026, 10, 3).plusYears(1);

            DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerCalendarService.getAllCustomerHolidays(dateFrom, dateTo, Set.of(), pageable));

            assertEquals("O intervalo máximo de consulta é de 1 ano", ex.getMessage());

            verifyNoInteractions(customerHolidayRepository, customerHolidayResponseMapper);
        }
    }

    @Nested
    class createHoliday {

        @BeforeEach
        void setUp() {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admEmail, null, List.of()));
        }

        @Test
        @DisplayName("deve criar o feriado com o administrator autenticado como o criador")
        void shouldCreateHolidayWithAuthenticatedAdminAsCreator() {

            when(customerHolidayRequestMapper.toEntity(customerCalendarRequestDTO)).thenReturn(customerHoliday);
            when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));
            when(customerHolidayRepository.save(customerHoliday)).thenReturn(customerHoliday);
            when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

            CustomerHolidayResponseDTO result = customerCalendarService.createHoliday(customerCalendarRequestDTO);

            assertNotNull(result);

            verify(customerHolidayRepository, times(1)).save(chArgCaptor.capture());
            CustomerHoliday savedValue = chArgCaptor.getValue();

            assertEquals(result.id(), savedValue.getId());
            assertEquals(result.holidayDate(), savedValue.getDate());
            assertEquals(result.shifts(), savedValue.getShifts());
            assertEquals(administrator.getId(), savedValue.getCreatedBy());

            verify(customerHolidayRequestMapper, times(1)).toEntity(customerCalendarRequestDTO);
            verify(administratorRepository, times(1)).findByEmail(admEmail);
            verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando a data do feriado já estiver cadastrada")
            void shouldThrowHasAlreadyHolidayDateExceptionWhenDateAlreadyHasHoliday() {
                when(customerHolidayRepository.existsByDate(customerCalendarRequestDTO.holidayDate())).thenReturn(true);

                HasAlreadyHolidayDateException ex = assertThrows(HasAlreadyHolidayDateException.class, () -> customerCalendarService.createHoliday(customerCalendarRequestDTO));
                
                assertEquals("Já existe uma feriado cadastrado nessa data", ex.getMessage());
                
                verify(customerHolidayRepository, times(1)).existsByDate(customerCalendarRequestDTO.holidayDate());
                
                verifyNoMoreInteractions(customerHolidayRepository);
                
                verifyNoInteractions(customerHolidayRequestMapper, administratorRepository, customerHolidayResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando o administrator autenticado não for encontrado")
            void shouldThrowAccessDeniedExceptionWhenAdministratorNotFound() {
                when(customerHolidayRequestMapper.toEntity(customerCalendarRequestDTO)).thenReturn(customerHoliday);
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.empty());

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerCalendarService.createHoliday(customerCalendarRequestDTO));

                assertEquals("Administrator não encontrado", ex.getMessage());

                verify(administratorRepository, times(1)).findByEmail(admEmail);
                verify(customerHolidayRepository, never()).save(any());
                verifyNoInteractions(customerHolidayResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando o administrator estiver inativo")
            void shouldThrowInactiveAccountExceptionWhenAdministratorIsInactive() {
                administrator.setStatus(GeneralStatus.INACTIVE);

                when(customerHolidayRequestMapper.toEntity(customerCalendarRequestDTO)).thenReturn(customerHoliday);
                when(administratorRepository.findByEmail(admEmail)).thenReturn(Optional.of(administrator));

                InactiveAccountException ex = assertThrows(InactiveAccountException.class, () -> customerCalendarService.createHoliday(customerCalendarRequestDTO));

                assertEquals("Administrador inativo no sistema", ex.getMessage());

                verify(administratorRepository, times(1)).findByEmail(admEmail);
                verify(customerHolidayRepository, never()).save(any());
                verifyNoInteractions(customerHolidayResponseMapper);
            }

            @Test
            @DisplayName("deve propagar a exception quando não houver usuário autenticado")
            void shouldPropagateAccessDeniedExceptionWhenUserIsNotAuthenticated() {
                SecurityContextHolder.clearContext();

                when(customerHolidayRequestMapper.toEntity(customerCalendarRequestDTO)).thenReturn(customerHoliday);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerCalendarService.createHoliday(customerCalendarRequestDTO));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoInteractions(administratorRepository);
                verify(customerHolidayRepository, never()).save(any());
                verifyNoInteractions(customerHolidayResponseMapper);
            }
        }
    }

    @Nested
    class updateHoliday {

        @Test
        void shouldUpdateHolidayAndReturnSaved() {
            when(customerHolidayRepository.findById(customerHoliday.getId())).thenReturn(Optional.of(customerHoliday));
            when(customerHolidayRepository.save(customerHoliday)).thenReturn(customerHoliday);
            when(customerHolidayResponseMapper.toDTO(customerHoliday)).thenReturn(customerHolidayResponseDTO);

            CustomerHolidayResponseDTO result = customerCalendarService.updateHoliday(customerHoliday.getId(), customerCalendarUpdateDTO);

            verify(customerHolidayRepository, times(1)).save(chArgCaptor.capture());
            CustomerHoliday savedValue = chArgCaptor.getValue();

            assertEquals(result.holidayDate(), savedValue.getDate());
            assertEquals(result.description(), savedValue.getDescription());
            assertEquals(result.shifts(), savedValue.getShifts());

            verify(customerHolidayRepository, times(1)).findById(customerHoliday.getId());
            verify(customerHolidayResponseMapper, times(1)).toDTO(customerHoliday);
        }

        @Test
        void shouldThrowCustomerHolidayNotFoundExceptionWhenHolidayDoesNotExist() {
            when(customerHolidayRepository.findById(customerHoliday.getId())).thenReturn(Optional.empty());

            CustomerHolidayNotFoundException ex = assertThrows(CustomerHolidayNotFoundException.class, () -> customerCalendarService.updateHoliday(customerHoliday.getId(), customerCalendarUpdateDTO));

            assertEquals("Feriado não encontrado", ex.getMessage());

            verifyNoMoreInteractions(customerHolidayRepository);
            verifyNoInteractions(customerHolidayRequestMapper, customerHolidayResponseMapper);
        }
    }

    @Nested
    class deleteHoliday {

        @Test
        void shouldDeleteExistingHoliday() {
            when(customerHolidayRepository.findById(customerHoliday.getId())).thenReturn(Optional.of(customerHoliday));

            customerCalendarService.deleteHoliday(customerHoliday.getId());

            verify(customerHolidayRepository, times(1)).findById(customerHoliday.getId());
            verify(customerHolidayRepository, times(1)).deleteById(customerHoliday.getId());
        }

        @Test
        void shouldThrowCustomerHolidayNotFoundExceptionWhenHolidayDoesNotExist() {
            when(customerHolidayRepository.findById(customerHoliday.getId())).thenReturn(Optional.empty());

            CustomerHolidayNotFoundException ex = assertThrows(CustomerHolidayNotFoundException.class, () -> customerCalendarService.deleteHoliday(customerHoliday.getId()));

            assertEquals("Feriado não encontrado", ex.getMessage());

            verifyNoMoreInteractions(customerHolidayRepository);
        }
    }

    /*
    * PERÍODOS LETIVOS
    * */

    @Nested
    class getCurrentTerm {

        @Test
        @DisplayName("deve montar a query com a data de hoje com base no timezone do customer")
        void shouldQueryTermContainingTodayInCustomerTimezone() {
            LocalDate todayWithCustomerZone = LocalDate.now(ZoneId.of(customer.getTimeZone()));

            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            when(customerTimeService.today(getCurrentTenant())).thenReturn(todayWithCustomerZone);
            when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(todayWithCustomerZone, todayWithCustomerZone)).thenReturn(Optional.of(customerTerm));
            when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

            CustomerTermResponseDTO result = customerCalendarService.getCurrentTerm();
            
            assertNotNull(result);
            assertEquals(customerTerm.getId(), result.id());
            assertEquals(customerTerm.getName(), result.name());

            verify(customerRepository, times(1)).findById(customer.getId());
            verify(customerTimeService, times(1)).today(getCurrentTenant());
            verify(customerTermRepository, times(1)).findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(todayWithCustomerZone, todayWithCustomerZone);
            verify(customerTermResponseMapper, times(1)).toDTO(customerTerm);
        }

        @Test
        @DisplayName("deve devolver o período letivo atual mapeado")
        void shouldReturnMappedCurrentTerm() {
            LocalDate today = LocalDate.of(2026, 10, 3);

            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            when(customerTimeService.today(customer.getId())).thenReturn(today);
            when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(any(), any())).thenReturn(Optional.of(customerTerm));
            when(customerTermResponseMapper.toDTO(any())).thenReturn(customerTermResponseDTO);

            CustomerTermResponseDTO result = customerCalendarService.getCurrentTerm();

            assertSame(customerTermResponseDTO, result);

            verify(customerTermResponseMapper, times(1)).toDTO(customerTerm);
            verifyNoMoreInteractions(customerTermResponseMapper);
        }

        @Test
        void shouldReturnNullWhenThereIsNoCurrentTerm() {
            LocalDate todayWithCustomerZone = LocalDate.now(ZoneId.of(customer.getTimeZone()));

            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            when(customerTimeService.today(getCurrentTenant())).thenReturn(todayWithCustomerZone);
            when(customerTermRepository.findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(todayWithCustomerZone, todayWithCustomerZone)).thenReturn(Optional.empty());

            CustomerTermResponseDTO result = customerCalendarService.getCurrentTerm();

            assertNull(result);

            verify(customerRepository, times(1)).findById(customer.getId());
            verify(customerTimeService, times(1)).today(getCurrentTenant());
            verify(customerTermRepository, times(1)).findFirstByStartTermLessThanEqualAndEndTermGreaterThanEqual(todayWithCustomerZone, todayWithCustomerZone);
            verify(customerTermResponseMapper, times(1)).toDTO(null);
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenTenantIsNull() {
            TenantContext.removeCurrentTenant();

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerCalendarService.getCurrentTerm());

            assertEquals("Customer ID não encontrado", ex.getMessage());

            verifyNoInteractions(customerTimeService, customerRepository, customerTermResponseMapper, customerTermRepository);
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenCustomerNotFound() {
            when(customerRepository.findById(customer.getId())).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerCalendarService.getCurrentTerm());

            assertEquals("Customer não encontrado", ex.getMessage());

            verify(customerRepository, times(1)).findById(customer.getId());
            verifyNoInteractions(customerTimeService, customerTermRepository, customerTermResponseMapper);
        }
    }

    @Nested
    class getAllCustomerTerms {

        @Test
        void shouldReturnTermsInRepositoryOrder() {
            CustomerTerm otherCustomerTerm = new CustomerTerm(
                    UUID.randomUUID(),
                    "Primeiro semestre de 2026",
                    LocalDate.of(2026, 2, 6),
                    LocalDate.of(2026, 6, 28)
            );
            otherCustomerTerm.assignCustomer(customer.getId());

            CustomerTermResponseDTO otherResponseDTO = new CustomerTermResponseDTO(
                    otherCustomerTerm.getId(),
                    otherCustomerTerm.getName(),
                    otherCustomerTerm.getStartTerm().toString(),
                    otherCustomerTerm.getEndTerm().toString()
            );

            when(customerTermRepository.findAllByOrderByStartTermDesc()).thenReturn(List.of(customerTerm, otherCustomerTerm));
            when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);
            when(customerTermResponseMapper.toDTO(otherCustomerTerm)).thenReturn(otherResponseDTO);

            List<CustomerTermResponseDTO> result = customerCalendarService.getAllCustomerTerms();

            assertEquals(List.of(customerTermResponseDTO, otherResponseDTO), result);

            verify(customerTermRepository, times(1)).findAllByOrderByStartTermDesc();
        }

        @Test
        void shouldReturnEmptyListWhenThereAreNoTerms() {
            when(customerTermRepository.findAllByOrderByStartTermDesc()).thenReturn(List.of());

            List<CustomerTermResponseDTO> result = customerCalendarService.getAllCustomerTerms();

            assertNotNull(result);
            assertTrue(result.isEmpty());

            verify(customerTermRepository, times(1)).findAllByOrderByStartTermDesc();
            verifyNoInteractions(customerTermResponseMapper);
        }
    }

    @Nested
    class createCustomerTerm {

        @Test
        @DisplayName("deve criar o novo período do customer e retornar o valor salvo")
        void shouldCreateTermAndReturnSaved() {
            when(customerTermRequestMapper.toEntity(customerTermRequestDTO)).thenReturn(customerTerm);
            when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
            when(customerTermRepository.save(customerTerm)).thenReturn(customerTerm);
            when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

            CustomerTermResponseDTO result = customerCalendarService.createCustomerTerm(customerTermRequestDTO);

            assertNotNull(result);

            verify(customerTermRepository, times(1)).save(ctArgCaptor.capture());
            CustomerTerm savedValue = ctArgCaptor.getValue();

            assertEquals(result.id(), savedValue.getId());
            assertEquals(result.startTerm(), savedValue.getStartTerm().toString());
            assertEquals(result.endTerm(), savedValue.getEndTerm().toString());

            verify(customerTermRequestMapper, times(1)).toEntity(customerTermRequestDTO);
            verify(customerTermResponseMapper, times(1)).toDTO(customerTerm);

            // evento
            ArgumentCaptor<CustomerTermCacheInvalidationEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerTermCacheInvalidationEvent.class);
            verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
            CustomerTermCacheInvalidationEvent eventArgCaptorValue = eventArgCaptor.getValue();

            assertEquals(customer.getId(), eventArgCaptorValue.customerId());
        }

        @Test
        @DisplayName("deve publicar o evento de invalidação de cache com o customerId correto")
        void shouldPublishCacheInvalidationEventWithCustomerId() {
            when(customerTermRequestMapper.toEntity(customerTermRequestDTO)).thenReturn(customerTerm);
            when(customerRepository.findById(getCurrentTenant())).thenReturn(Optional.of(customer));
            when(customerTermRepository.save(customerTerm)).thenReturn(customerTerm);
            when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

            customerCalendarService.createCustomerTerm(customerTermRequestDTO);

            ArgumentCaptor<CustomerTermCacheInvalidationEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerTermCacheInvalidationEvent.class);

            verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
            CustomerTermCacheInvalidationEvent eventArgCaptorValue = eventArgCaptor.getValue();

            assertEquals(customer.getId(), eventArgCaptorValue.customerId());
        }
        
        @Nested
        class failureCases {

            private static Stream<Arguments> customerTermRequestDtoProvider() {
                return Stream.of(
                        Arguments.of(new CustomerTermRequestDTO("Name", null, LocalDate.of(2026, 12, 31))),
                        Arguments.of(new CustomerTermRequestDTO("Name", LocalDate.of(2026, 7, 1), null)),
                        Arguments.of(new CustomerTermRequestDTO("Name", null, null))
                );
            }

            @ParameterizedTest
            @MethodSource("customerTermRequestDtoProvider")
            void shouldThrowDomainValidationExceptionWhenStartOrEndIsNull(CustomerTermRequestDTO dto) {
                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerCalendarService.createCustomerTerm(dto));

                assertEquals("As datas de início e fim são obrigatórias", ex.getMessage());

                verifyNoInteractions(customerTermRequestMapper, customerRepository, customerTermRepository, customerTermResponseMapper, eventPublisher);
            }

            @Test
            void shouldThrowDomainValidationExceptionWhenStartEqualsEnd() {
                LocalDate sameDay = LocalDate.of(2026, 7, 1);
                CustomerTermRequestDTO dto = new CustomerTermRequestDTO("Segundo semestre de 2026", sameDay, sameDay);

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerCalendarService.createCustomerTerm(dto));

                assertEquals("A data de início deve ser anterior à data de fim", ex.getMessage());

                verifyNoInteractions(customerTermRequestMapper, customerRepository, customerTermRepository, customerTermResponseMapper, eventPublisher);
            }

            @Test
            void shouldThrowDomainValidationExceptionWhenStartIsAfterEnd() {
                CustomerTermRequestDTO dto = new CustomerTermRequestDTO("Segundo semestre de 2026", LocalDate.of(2026, 12, 31), LocalDate.of(2026, 7, 1));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerCalendarService.createCustomerTerm(dto));

                assertEquals("A data de início deve ser anterior à data de fim", ex.getMessage());

                verifyNoInteractions(customerTermRequestMapper, customerRepository, customerTermRepository, customerTermResponseMapper, eventPublisher);
            }

            @Test
            void shouldThrowHasAlreadyTermDataExistsExceptionWhenPeriodOverlaps() {
                when(customerTermRepository.existsOverlapping(customerTermRequestDTO.startTerm(), customerTermRequestDTO.endTerm())).thenReturn(true);

                HasAlreadyTermDataExistsException ex = assertThrows(HasAlreadyTermDataExistsException.class, () -> customerCalendarService.createCustomerTerm(customerTermRequestDTO));

                assertEquals("O período informado se sobrepõe a outro período letivo", ex.getMessage());

                verify(customerTermRepository, times(1)).existsOverlapping(customerTermRequestDTO.startTerm(), customerTermRequestDTO.endTerm());
                verifyNoMoreInteractions(customerTermRepository);
                verifyNoInteractions(customerTermRequestMapper, customerRepository, customerTermResponseMapper, eventPublisher);
            }

            @Test
            void shouldThrowAccessDeniedExceptionWhenTenantIsNull() {
                TenantContext.removeCurrentTenant();

                when(customerTermRequestMapper.toEntity(customerTermRequestDTO)).thenReturn(customerTerm);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerCalendarService.createCustomerTerm(customerTermRequestDTO));

                assertEquals("Customer ID não encontrado", ex.getMessage());

                verify(customerTermRepository, never()).save(any());
                verifyNoInteractions(customerRepository, customerTermResponseMapper, eventPublisher);
            }
        }
    }

    @Nested
    class updateCustomerTerm {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve validar e checar a sobreposição com ambas novas datas")
            void shouldValidateAndCheckOverlapWithBothNewDates() {
                LocalDate startDate = LocalDate.of(2027, 2, 3);
                LocalDate endDate = LocalDate.of(2027, 12, 18);

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, startDate,  endDate);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
                when(customerTermRepository.existsOverlappingExcluding(startDate, endDate, customerTerm.getId())).thenReturn(false);
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

                customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO);

                verify(customerTermRepository, times(1)).findById(customerTerm.getId());
                verify(customerTermRepository, times(1)).existsOverlappingExcluding(startDate, endDate, customerTerm.getId());
                verify(customerTermResponseMapper, times(1)).toDTO(customerTerm);

                ArgumentCaptor<CustomerTermCacheInvalidationEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerTermCacheInvalidationEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                CustomerTermCacheInvalidationEvent savedValue = eventArgCaptor.getValue();

                assertEquals(customer.getId(), savedValue.customerId());

            }

            @Test
            @DisplayName("deve usar a data atual de térmido do período quando apenas o inicio for informado")
            void shouldUseCurrentEndWhenOnlyStartIsProvided() {
                LocalDate startDate = LocalDate.of(2026, 2, 3);
                LocalDate endDate = customerTerm.getEndTerm();

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, startDate,  null);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
                when(customerTermRepository.existsOverlappingExcluding(startDate, endDate, customerTerm.getId())).thenReturn(false);
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

                CustomerTermResponseDTO result = customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO);

                verify(customerTermRequestMapper, times(1)).updateFromDTO(updateDTO, customerTerm);
                assertSame(customerTermResponseDTO, result);
            }

            @Test
            @DisplayName("deve usar a data atual de início do período quando apenas o término for informado")
            void shouldUseCurrentStartWhenOnlyEndIsProvided() {
                LocalDate startDate = customerTerm.getStartTerm();
                LocalDate endDate = LocalDate.of(2026, 6, 12);

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, null,  endDate);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
                when(customerTermRepository.existsOverlappingExcluding(startDate, endDate, customerTerm.getId())).thenReturn(false);
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

                CustomerTermResponseDTO result = customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO);

                verify(customerTermRequestMapper, times(1)).updateFromDTO(updateDTO, customerTerm);
                assertSame(customerTermResponseDTO, result);
            }

            @Test
            @DisplayName("deve usar as datas atuais  quando nenhuma data for informada")
            void shouldUseCurrentDatesWhenNoDatesAreProvided() {
                LocalDate startDate = customerTerm.getStartTerm();
                LocalDate endDate = customerTerm.getEndTerm();

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO("exemple_name", null, null);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
                when(customerTermRepository.existsOverlappingExcluding(startDate, endDate, customerTerm.getId())).thenReturn(false);
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerTermResponseMapper.toDTO(customerTerm)).thenReturn(customerTermResponseDTO);

                CustomerTermResponseDTO result = customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO);

                verify(customerTermRequestMapper, times(1)).updateFromDTO(updateDTO, customerTerm);
                assertSame(customerTermResponseDTO, result);
            }

        }
        
        @Nested
        class failureCases {

            @Test
            void shouldThrowCustomerTermNotFoundExceptionWhenTermDoesNotExist() {
                LocalDate startDate = LocalDate.of(2027, 2, 3);
                LocalDate endDate = LocalDate.of(2027, 12, 18);

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, startDate,  endDate);
                
                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.empty());

                CustomerTermNotFoundException ex = assertThrows(CustomerTermNotFoundException.class, () -> customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO));
                
                assertEquals("Período letivo não encontrado", ex.getMessage());
                
                verifyNoMoreInteractions(customerTermRepository);
                
                verifyNoInteractions(customerRepository, customerTermRequestMapper, eventPublisher, customerTermResponseMapper);

            }

            @Test
            @DisplayName("deve lançar exception quando o período a ser modificado é inválido")
            void shouldThrowDomainValidationExceptionWhenMergedPeriodIsInvalid() {
                LocalDate startDate = LocalDate.of(2028, 2, 3); // inicio com data de 2028
                LocalDate endDate = LocalDate.of(2027, 12, 18); // final com data de 2027

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, startDate,  endDate);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO));

                assertEquals("A data de início deve ser anterior à data de fim", ex.getMessage());

                verifyNoMoreInteractions(customerTermRepository);

                verifyNoInteractions(customerRepository, customerTermRequestMapper, eventPublisher, customerTermResponseMapper);

            }

            @Test
            @DisplayName("deve lançar exception quando o período ultrapassa o outro período ja existente")
            void shouldThrowHasAlreadyTermDataExistsExceptionWhenPeriodOverlapsAnotherTerm() {
                LocalDate startDate = LocalDate.of(2027, 2, 3);
                LocalDate endDate = LocalDate.of(2027, 12, 18);

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, startDate,  endDate);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
                when(customerTermRepository.existsOverlappingExcluding(updateDTO.startTerm(), updateDTO.endTerm(), customerTerm.getId()))
                        .thenReturn(true);

                HasAlreadyTermDataExistsException ex = assertThrows(HasAlreadyTermDataExistsException.class, () -> customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO));

                assertEquals("O período informado se sobrepõe a outro período letivo", ex.getMessage());

                verifyNoMoreInteractions(customerTermRepository);

                verifyNoInteractions(customerRepository, customerTermRequestMapper, eventPublisher, customerTermResponseMapper);

            }

            @Test
            @DisplayName("deve lançar exception quando não houver tenant no contexto")
            void shouldThrowAccessDeniedExceptionWhenTenantIsNull() {
                TenantContext.removeCurrentTenant();

                LocalDate startDate = LocalDate.of(2027, 2, 3);
                LocalDate endDate = LocalDate.of(2027, 12, 18);

                CustomerTermUpdateDTO updateDTO = new CustomerTermUpdateDTO(null, startDate, endDate);

                when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
                when(customerTermRepository.existsOverlappingExcluding(startDate, endDate, customerTerm.getId())).thenReturn(false);

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerCalendarService.updateCustomerTerm(customerTerm.getId(), updateDTO));

                assertEquals("Customer ID não encontrado", ex.getMessage());

                verifyNoInteractions(customerRepository, eventPublisher, customerTermResponseMapper);
            }
        }
    }

    @Nested
    class deleteCustomerTerm {

        @Test
        void shouldDeleteTermAndPublishCacheInvalidationEvent() {
            when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.of(customerTerm));
            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            
            customerCalendarService.deleteCustomerTerm(customerTerm.getId());
            
            verify(customerTermRepository, times(1)).findById(customerTerm.getId());
            verify(customerTermRepository, times(1)).delete(customerTerm);
            verify(customerRepository, times(1)).findById(customer.getId());
            
            ArgumentCaptor<CustomerTermCacheInvalidationEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerTermCacheInvalidationEvent.class);
            verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
            CustomerTermCacheInvalidationEvent savedValue = eventArgCaptor.getValue();
            
            assertEquals(customer.getId(), savedValue.customerId());
        }

        @Test
        void shouldThrowCustomerTermNotFoundExceptionWhenTermDoesNotExist() {
            when(customerTermRepository.findById(customerTerm.getId())).thenReturn(Optional.empty());

            CustomerTermNotFoundException ex = assertThrows(CustomerTermNotFoundException.class, () -> customerCalendarService.deleteCustomerTerm(customerTerm.getId()));

            assertEquals("Período letivo não encontrado", ex.getMessage());

            verifyNoMoreInteractions(customerTermRepository);

            verifyNoInteractions(customerRepository, eventPublisher);
        }
    }
}
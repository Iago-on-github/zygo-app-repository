package com.travel_system.backend_app.service;

import com.google.firebase.auth.multitenancy.Tenant;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.interfaces.mappers.CustomerRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CustomerResponseMapper;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.AddressRequestDTO;
import com.travel_system.backend_app.model.dtos.request.ChangeCustomerPlanPayload;
import com.travel_system.backend_app.model.dtos.request.CustomerChangeStatusDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerOperationDataRequestDTO;
import com.travel_system.backend_app.model.dtos.request.CustomerUpdateDTO;
import com.travel_system.backend_app.model.dtos.response.AddressResponseDTO;
import com.travel_system.backend_app.model.dtos.response.CustomerOperationDataResponseDTO;
import com.travel_system.backend_app.model.dtos.security.SensitiveOperationAuthorizationResult;
import com.travel_system.backend_app.model.dtos.security.SensitiveOperationResponseDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.CityRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @BeforeEach
    void setUp() {
        UUID customerId = UUID.randomUUID();
        admEmail = "admin@gmail.com";

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(admEmail, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        TenantContext.setCurrentTenant(customerId);

        city = new City(
                LocalDate.now().minusDays(60),
                LocalDate.now().minusDays(60),
                GeneralStatus.ACTIVE,
                CitySize.CITY,
                "Feira de Santana",
                UUID.randomUUID()
        );

        Address address = new Address(
                UUID.randomUUID(),
                "Avenida Maria Quitéria",
                1820,
                "Kalilândia",
                "Feira de Santana",
                "44001344",
                "Sala 204"
        );

        customer = new Customer(
                customerId,
                "Rota Universitária",
                "rota-universitaria",
                "Rota Universitária Transportes LTDA",
                "11222333000181",
                "contato@rotauni.com.br",
                "75988887777",
                GeneralStatus.ACTIVE,
                city,
                ClientSector.PRIVATE_CLIENT,
                "https://cdn.exemplo.com/customers/rota-universitaria.png",
                address,
                null,
                null,
                false,
                true,
                LocalDate.now().minusDays(60),
                30,
                30,
                7,
                CustomerPlan.LITE,
                new HashSet<>(Set.of(Shift.MORNING, Shift.NIGHT)),
                new HashSet<>(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)),
                "America/Bahia",
                true,
                Instant.now().minus(60, ChronoUnit.DAYS),
                Instant.now().minus(2, ChronoUnit.DAYS)
        );

        customerOperationDataResponseDTO = new CustomerOperationDataResponseDTO(
                customer.getId(),
                customer.getName(),
                customer.getSlug(),
                customer.getLegalName(),
                customer.getCnpj(),
                customer.getContactEmail(),
                customer.getContactTelephone(),
                customer.getStatus(),
                city.getName(),
                customer.getClientSector(),
                customer.getLogoUrl(),
                new AddressResponseDTO(
                        address.getId(),
                        address.getStreet(),
                        address.getNumber(),
                        address.getNeighborhood(),
                        address.getCity(),
                        address.getCep(),
                        address.getComplement()
                ),
                customer.getPlan(),
                customer.getCreatedAt(),
                customer.getUpdatedAt()
        );

        customerOperationDataRequestDTO = new CustomerOperationDataRequestDTO(
                customer.getName(),
                customer.getSlug(),
                customer.getLegalName(),
                customer.getCnpj(),
                customer.getContactEmail(),
                customer.getContactTelephone(),
                city.getId(),
                customer.getClientSector(),
                new AddressRequestDTO(
                        address.getStreet(),
                        address.getNumber(),
                        address.getNeighborhood(),
                        address.getCity(),
                        address.getCep(),
                        address.getComplement()
                )
        );

        customerUpdateDTO = new CustomerUpdateDTO(
                "Rota Acadêmica",
                "rota-academica",
                "Rota Acadêmica Transportes LTDA",
                "contato@rotaacademica.com.br",
                "75977776666",
                new AddressRequestDTO(
                        "Rua Barão de Cotegipe",
                        455,
                        "Centro",
                        "Feira de Santana",
                        "44001195",
                        "Andar 2"
                )
        );

        changeCustomerPlanPayload = new ChangeCustomerPlanPayload(customer.getCnpj(), CustomerPlan.PRO);
        customerChangeStatusDTO = new CustomerChangeStatusDTO(customer.getCnpj(), GeneralStatus.INACTIVE);

        sensitiveOperation = new SensitiveOperation(
                UUID.randomUUID(),
                SensitiveOperationType.CHANGE_CUSTOMER_PLAN,
                admEmail,
                "{\"cnpj\":\"11222333000181\",\"newPlan\":\"PRO\"}",
                "fake-verification-token-hash",
                SensitiveOperationStatus.PENDING,
                Instant.now().plus(10, ChronoUnit.MINUTES),
                null,
                null,
                null
        );

        sensitiveOperationAuthorizationResult = new SensitiveOperationAuthorizationResult("fake-pure-token", sensitiveOperation);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.removeCurrentTenant();
    }

    @InjectMocks
    private CustomerService customerService;

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private CityRepository cityRepository;

    @Mock
    private  SetupAuthenticationService setupAuthenticationService;
    @Mock
    private  SensitiveOperationService sensitiveOperationService;

    @Mock
    private CustomerResponseMapper customerResponseMapper;
    @Mock
    private CustomerRequestMapper customerRequestMapper;

    private Customer customer;
    private City city;
    private SensitiveOperation sensitiveOperation;

    private CustomerOperationDataResponseDTO customerOperationDataResponseDTO;
    private CustomerOperationDataRequestDTO customerOperationDataRequestDTO;
    private CustomerUpdateDTO customerUpdateDTO;
    private ChangeCustomerPlanPayload changeCustomerPlanPayload;
    private CustomerChangeStatusDTO customerChangeStatusDTO;
    private SensitiveOperationAuthorizationResult sensitiveOperationAuthorizationResult;

    private String admEmail;

    private ArgumentCaptor<Customer> customerArgCaptor = ArgumentCaptor.forClass(Customer.class);

    @Nested 
    class getAllCustomers {

        @Test
        @DisplayName("deve normalizar os parâmetros do filtro antes de mandar para a query")
        void shouldNormalizeFiltersBeforeQuerying() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Customer> pageMock = new PageImpl<>(List.of(customer), pageable, 20);

            String unnormalizedName = " NameExemplE ";
            String unnormalizedCnpj = "12.345.678/0001-95";
            String unnormalizedContactEmail = "Email@ConTato.com";
            String unnormalizedContactTelephone = "(75) 33333-1111";
            GeneralStatus status = GeneralStatus.ACTIVE;
            ClientSector clientSector = ClientSector.PUBLIC_CLIENT;
            CustomerPlan plan = CustomerPlan.LITE;

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(pageMock);
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers(unnormalizedName, unnormalizedCnpj, unnormalizedContactEmail, unnormalizedContactTelephone, status, clientSector, plan, pageable);

            assertNotNull(result);
            assertEquals(List.of(customerOperationDataResponseDTO), result.getContent());

            ArgumentCaptor<String> nameCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> cnpjCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> contactEmailCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> contactTelephoneCaptor = ArgumentCaptor.forClass(String.class);

            // os demais filtros devem chegar ao repository sem alteração
            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    nameCaptor.capture(),
                    cnpjCaptor.capture(),
                    contactEmailCaptor.capture(),
                    contactTelephoneCaptor.capture(),
                    eq(status),
                    eq(clientSector),
                    eq(plan),
                    eq(pageable)
            );

            assertEquals("NameExemplE", nameCaptor.getValue());
            assertEquals("12345678000195", cnpjCaptor.getValue());
            assertEquals("email@contato.com", contactEmailCaptor.getValue());
            assertEquals("+5575333331111", contactTelephoneCaptor.getValue());
        }

        @Test
        @DisplayName("deve conveter os campos vazios para null")
        void shouldConvertBlankFiltersToNull() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Customer> pageMock = new PageImpl<>(List.of(customer), pageable, 20);

            String unnormalizedName = " ";
            String unnormalizedCnpj = "";
            String unnormalizedContactEmail = "         ";
            String unnormalizedContactTelephone = "";
            GeneralStatus status = GeneralStatus.ACTIVE;
            ClientSector clientSector = ClientSector.PUBLIC_CLIENT;
            CustomerPlan plan = CustomerPlan.LITE;

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(pageMock);
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers(unnormalizedName, unnormalizedCnpj, unnormalizedContactEmail, unnormalizedContactTelephone, status, clientSector, plan, pageable);

            assertNotNull(result);
            assertEquals(List.of(customerOperationDataResponseDTO), result.getContent());

            ArgumentCaptor<String> nameCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> cnpjCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> contactEmailCaptor = ArgumentCaptor.forClass(String.class);
            ArgumentCaptor<String> contactTelephoneCaptor = ArgumentCaptor.forClass(String.class);

            // os demais filtros devem chegar ao repository sem alteração
            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    nameCaptor.capture(),
                    cnpjCaptor.capture(),
                    contactEmailCaptor.capture(),
                    contactTelephoneCaptor.capture(),
                    eq(status),
                    eq(clientSector),
                    eq(plan),
                    eq(pageable)
            );

            assertNull(nameCaptor.getValue());
            assertNull(cnpjCaptor.getValue());
            assertNull(contactEmailCaptor.getValue());
            assertNull(contactTelephoneCaptor.getValue());
        }

        @Test
        void shouldTrimName() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Customer> pageMock = new PageImpl<>(List.of(customer), pageable, 20);

            String unnormalizedName = " Exemplo de Nome ";
            GeneralStatus status = GeneralStatus.ACTIVE;
            ClientSector clientSector = ClientSector.PUBLIC_CLIENT;
            CustomerPlan plan = CustomerPlan.LITE;

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(pageMock);
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers(unnormalizedName, "", "", "", status, clientSector, plan, pageable);

            assertNotNull(result);
            assertEquals(List.of(customerOperationDataResponseDTO), result.getContent());

            ArgumentCaptor<String> nameCaptor = ArgumentCaptor.forClass(String.class);

            // os demais filtros devem chegar ao repository sem alteração
            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    nameCaptor.capture(),
                    any(),
                    any(),
                    any(),
                    eq(status),
                    eq(clientSector),
                    eq(plan),
                    eq(pageable)
            );

            assertEquals("Exemplo de Nome", nameCaptor.getValue());
        }

        @Test
        void shouldDefaultToActiveStatusWhenStatusIsNull() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Customer> pageMock = new PageImpl<>(List.of(customer), pageable, 20);

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(pageMock);
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers("", "", "", "", null, ClientSector.PUBLIC_CLIENT, CustomerPlan.LITE, pageable);

            assertNotNull(result);
            assertEquals(List.of(customerOperationDataResponseDTO), result.getContent());

            ArgumentCaptor<GeneralStatus> statusCaptor = ArgumentCaptor.forClass(GeneralStatus.class);

            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    any(),
                    any(),
                    any(),
                    any(),
                    statusCaptor.capture(),
                    any(),
                    any(),
                    eq(pageable)
            );

            assertEquals(GeneralStatus.ACTIVE, statusCaptor.getValue());
        }

        @Test
        void shouldPassGivenStatusSectorPlanAndPageable() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Customer> pageMock = new PageImpl<>(List.of(customer), pageable, 20);

            GeneralStatus status = GeneralStatus.INACTIVE;

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(pageMock);
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers("", "", "", "", status, ClientSector.PUBLIC_CLIENT, CustomerPlan.LITE, pageable);

            assertNotNull(result);
            assertEquals(List.of(customerOperationDataResponseDTO), result.getContent());

            ArgumentCaptor<GeneralStatus> statusCaptor = ArgumentCaptor.forClass(GeneralStatus.class);

            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    any(),
                    any(),
                    any(),
                    any(),
                    statusCaptor.capture(),
                    any(),
                    any(),
                    eq(pageable)
            );

            assertEquals(status, statusCaptor.getValue());
        }

        @Test
        void shouldReturnMappedPage() {
            PageRequest pageable = PageRequest.of(0, 15);
            PageImpl<Customer> pageMock = new PageImpl<>(List.of(customer), pageable, 20);

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(pageMock);
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers("", "", "", "", GeneralStatus.INACTIVE, ClientSector.PUBLIC_CLIENT, CustomerPlan.LITE, pageable);

            assertNotNull(result);
            assertEquals(List.of(customerOperationDataResponseDTO), result.getContent());

            assertEquals(20, result.getTotalElements());
            assertEquals(2, result.getTotalPages());
            assertEquals(15, result.getSize());

            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            );

            verify(customerResponseMapper, times(1)).toDTO(customer);
        }

        @Test
        void shouldReturnEmptyPageWhenNoCustomersMatch() {
            PageRequest pageable = PageRequest.of(0, 15);

            when(customerRepository.findAllByOptionalFilters(any(), any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(Page.empty());

            Page<CustomerOperationDataResponseDTO> result = customerService.getAllCustomers("", "", "", "", GeneralStatus.INACTIVE, ClientSector.PUBLIC_CLIENT, CustomerPlan.LITE, pageable);

            assertNotNull(result);
            assertTrue(result.isEmpty());

            verify(customerRepository, times(1)).findAllByOptionalFilters(
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    any(),
                    eq(pageable)
            );

            verify(customerResponseMapper, never()).toDTO(customer);
        }
    }

    @Nested
    class findById {
        
        @Test
        void shouldReturnCustomerWhenIdExists() {
            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            CustomerOperationDataResponseDTO result = customerService.findById(customer.getId());
            
            assertNotNull(result);
            assertEquals(result, customerOperationDataResponseDTO);
            
            verify(customerRepository, times(1)).findById(customer.getId());
            verify(customerResponseMapper, times(1)).toDTO(customer);
        }

        @Test
        void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
            when(customerRepository.findById(customer.getId())).thenReturn(Optional.empty());

            CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerService.findById(customer.getId()));

            assertEquals("Customer não encontrado", ex.getMessage());

            verify(customerRepository, times(1)).findById(customer.getId());
            verify(customerResponseMapper, never()).toDTO(customer);
        }
    }
    
    @Nested
    class findBySlug {

        @Test
        void shouldReturnCustomerWhenSlugExists() {
            when(customerRepository.findBySlug(customer.getSlug())).thenReturn(Optional.of(customer));
            when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

            CustomerOperationDataResponseDTO result = customerService.findBySlug(customer.getSlug());

            assertNotNull(result);
            assertEquals(customerOperationDataResponseDTO, result);

            verify(customerRepository, times(1)).findBySlug(customer.getSlug());
            verify(customerResponseMapper, times(1)).toDTO(customer);
        }

        @Test
        void shouldThrowCustomerNotFoundExceptionWhenSlugDoesNotExist() {
            String nonexistentSlug = "slug-inexistente";

            when(customerRepository.findBySlug(nonexistentSlug)).thenReturn(Optional.empty());

            CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerService.findBySlug(nonexistentSlug));

            assertEquals("Customer não encontrado", ex.getMessage());

            verify(customerRepository, times(1)).findBySlug(nonexistentSlug);
            verifyNoInteractions(customerResponseMapper);
        }
    }

    @Nested
    class createCustomer {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve criar o customer com os campos normalizados")
            void shouldCreateCustomerWithNormalizedFields() {
                customer.setCity(null);
                customerOperationDataRequestDTO = new CustomerOperationDataRequestDTO(
                        customer.getName(),
                        "rotA-universitaria ",
                        customer.getLegalName(),
                        " 12.345.678/0001-95",
                        "EmaiL@ConTato.com",
                        "(75) 9 8888-1111",
                        city.getId(),
                        customer.getClientSector(),
                        customerOperationDataRequestDTO.addressRequest()
                );

                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRequestMapper.toEntity(customerOperationDataRequestDTO)).thenReturn(customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.createCustomer(customerOperationDataRequestDTO);

                assertNotNull(result);

                assertEquals(customerOperationDataResponseDTO, result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertNotNull(savedValue.getCity());

                assertEquals("12345678000195", savedValue.getCnpj());
                assertEquals("email@contato.com", savedValue.getContactEmail());
                assertEquals("+5575988881111", savedValue.getContactTelephone());
                assertEquals("rota-universitaria", savedValue.getSlug());

                verify(cityRepository, times(1)).findById(customerOperationDataRequestDTO.cityId());
                verify(customerRequestMapper, times(1)).toEntity(customerOperationDataRequestDTO);
                verify(customerResponseMapper, times(1)).toDTO(customer);
            }

            @Test
            @DisplayName("deve conectar o customer à cidade")
            void shouldLinkCustomerToCity() {
                customer.setCity(null);

                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRequestMapper.toEntity(customerOperationDataRequestDTO)).thenReturn(customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.createCustomer(customerOperationDataRequestDTO);

                assertNotNull(result);

                assertEquals(customerOperationDataResponseDTO, result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertNotNull(savedValue.getCity());

                verify(cityRepository, times(1)).findById(customerOperationDataRequestDTO.cityId());
                verify(customerRequestMapper, times(1)).toEntity(customerOperationDataRequestDTO);
                verify(customerResponseMapper, times(1)).toDTO(customer);

            }

            @Test
            @DisplayName("deve checar a duplicidade usando os valores já normalizados providos do dto")
            void shouldCheckDuplicatesUsingNormalizedValues() {
                customerOperationDataRequestDTO = new CustomerOperationDataRequestDTO(
                        customer.getName(),
                        "rotA-universitaria ",
                        customer.getLegalName(),
                        " 12.345.678/0001-95",
                        "EmaiL@ConTato.com",
                        "(75) 9 8888-1111",
                        city.getId(),
                        customer.getClientSector(),
                        customerOperationDataRequestDTO.addressRequest()
                );

                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));

                when(customerRepository.existsByCnpjIgnoringTenant("12345678000195")).thenReturn(false);
                when(customerRepository.existsBySlugIgnoringTenant("rota-universitaria")).thenReturn(false);
                when(customerRepository.existsByContactEmailIgnoringTenant("email@contato.com")).thenReturn(false);
                when(customerRepository.existsByContactTelephoneIgnoringTenant("+5575988881111")).thenReturn(false);

                when(customerRequestMapper.toEntity(customerOperationDataRequestDTO)).thenReturn(customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.createCustomer(customerOperationDataRequestDTO);

                assertNotNull(result);

                assertEquals(customerOperationDataResponseDTO, result);

                verify(customerRepository, times(1)).existsByCnpjIgnoringTenant("12345678000195");
                verify(customerRepository, times(1)).existsBySlugIgnoringTenant("rota-universitaria");
                verify(customerRepository, times(1)).existsByContactEmailIgnoringTenant("email@contato.com");
                verify(customerRepository, times(1)).existsByContactTelephoneIgnoringTenant("+5575988881111");
            }

            @Test
            @DisplayName("deve retornar o DTO mapeado a partir da entidade devolvida pelo save")
            void shouldReturnSavedCustomerMapped() {
                // instância diferente da enviada ao save, para garantir que o DTO vem do customer salvo
                Customer savedCustomer = new Customer();
                savedCustomer.setId(UUID.randomUUID());

                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRequestMapper.toEntity(customerOperationDataRequestDTO)).thenReturn(customer);
                when(customerRepository.save(customer)).thenReturn(savedCustomer);
                when(customerResponseMapper.toDTO(savedCustomer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.createCustomer(customerOperationDataRequestDTO);

                assertSame(customerOperationDataResponseDTO, result);

                verify(customerRepository, times(1)).save(customer);
                verify(customerResponseMapper, times(1)).toDTO(savedCustomer);
                verifyNoMoreInteractions(customerResponseMapper);
            }
        }
        
        @Nested
        class failureCases {

            @Test
            void shouldThrowCityNotFoundExceptionWhenCityDoesNotExist() {
                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.empty());

                CityNotFoundException ex = assertThrows(CityNotFoundException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("City não encontrada", ex.getMessage());

                verify(cityRepository, times(1)).findById(customerOperationDataRequestDTO.cityId());
                verifyNoInteractions(customerRepository, customerRequestMapper, customerResponseMapper);
            }

            @Test
            void shouldThrowDomainValidationExceptionWhenCityIsInactive() {
                city.setStatus(GeneralStatus.INACTIVE);

                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("A cidade informada não está ativa no sistema", ex.getMessage());

                verify(cityRepository, times(1)).findById(customerOperationDataRequestDTO.cityId());
                verifyNoInteractions(customerRepository, customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando já existir um customer com o mesmo CNPJ")
            void shouldThrowDuplicateResourceExceptionWhenCnpjAlreadyExists() {
                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRepository.existsByCnpjIgnoringTenant("11222333000181")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("Customer com esse CNPJ já existe no sistema", ex.getMessage());

                verify(customerRepository, times(1)).existsByCnpjIgnoringTenant("11222333000181");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando já existir um customer com o mesmo slug")
            void shouldThrowDuplicateResourceExceptionWhenSlugAlreadyExists() {
                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRepository.existsBySlugIgnoringTenant("rota-universitaria")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("Customer com esse slug já existe no sistema", ex.getMessage());

                verify(customerRepository, times(1)).existsBySlugIgnoringTenant("rota-universitaria");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando já existir um customer com o mesmo nome legal")
            void shouldThrowDuplicateResourceExceptionWhenLegalNameAlreadyExists() {
                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRepository.existsByLegalNameIgnoringTenant("Rota Universitária Transportes LTDA")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("Customer com esse nome legal já existe no sistema", ex.getMessage());

                verify(customerRepository, times(1)).existsByLegalNameIgnoringTenant("Rota Universitária Transportes LTDA");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando já existir um customer com o mesmo email de contato")
            void shouldThrowDuplicateResourceExceptionWhenContactEmailAlreadyExists() {
                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRepository.existsByContactEmailIgnoringTenant("contato@rotauni.com.br")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("Customer com esse email de contato já existe no sistema", ex.getMessage());

                verify(customerRepository, times(1)).existsByContactEmailIgnoringTenant("contato@rotauni.com.br");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando já existir um customer com o mesmo telefone de contato")
            void shouldThrowDuplicateResourceExceptionWhenContactTelephoneAlreadyExists() {
                when(cityRepository.findById(customerOperationDataRequestDTO.cityId())).thenReturn(Optional.of(city));
                when(customerRepository.existsByContactTelephoneIgnoringTenant("+5575988887777")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.createCustomer(customerOperationDataRequestDTO));

                assertEquals("Customer com esse telefone de contato já existe no sistema", ex.getMessage());

                verify(customerRepository, times(1)).existsByContactTelephoneIgnoringTenant("+5575988887777");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }
        }
    }

    @Nested
    class updateCustomer {

        @Nested
        class successCases {

            @Test
            void shouldUpdateAndReturnSavedCustomer() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateEntityFromDTO(customerUpdateDTO, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), customerUpdateDTO);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(customerUpdateDTO.slug(), savedValue.getSlug());
                assertEquals(customerUpdateDTO.contactEmail(), savedValue.getContactEmail());
                assertEquals("+5575977776666", savedValue.getContactTelephone());

                verify(customerRepository, times(1)).findById(customer.getId());
                verify(customerRequestMapper, times(1)).updateEntityFromDTO(customerUpdateDTO, customer);
                verify(customerResponseMapper, times(1)).toDTO(customer);
            }

            @Test
            void shouldSkipAllChecksWhenFieldsAreNull() {
                customerUpdateDTO = new CustomerUpdateDTO(null, null, null, null, null, null);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), customerUpdateDTO);

                assertEquals(customerOperationDataResponseDTO, result);

                // os dados atuais são preservados
                assertEquals("rota-universitaria", customer.getSlug());
                assertEquals("Rota Universitária Transportes LTDA", customer.getLegalName());
                assertEquals("contato@rotauni.com.br", customer.getContactEmail());
                assertEquals("75988887777", customer.getContactTelephone());

                verify(customerRequestMapper, times(1)).updateEntityFromDTO(customerUpdateDTO, customer);

                // apenas a busca e o save: nenhuma checagem de duplicidade é feita
                verify(customerRepository, times(1)).findById(customer.getId());
                verify(customerRepository, times(1)).save(customer);
                verifyNoMoreInteractions(customerRepository);
            }

            // slug
            @Test
            @DisplayName("deve normalizar o slug e salvar quando disponível")
            void shouldNormalizeAndUpdateSlugWhenChangedAndAvailable() {
                customerUpdateDTO = new CustomerUpdateDTO(
                        null,
                        "roTA-acadeMica ",
                        null,
                        null,
                        null,
                        null
                );
                
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsBySlugIgnoringTenant("rota-academica")).thenReturn(false);
                doNothing().when(customerRequestMapper).updateEntityFromDTO(customerUpdateDTO, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), customerUpdateDTO);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals("rota-academica", savedValue.getSlug());

                verify(customerRepository, times(1)).existsBySlugIgnoringTenant("rota-academica");
            }

            @Test
            @DisplayName("não deve checar o slug quando ele normalizado for igual ao atual")
            void shouldNotCheckSlugWhenNormalizedSlugIsSameAsCurrent() {
                customerUpdateDTO = new CustomerUpdateDTO(
                        null,
                        customer.getSlug(),
                        null,
                        null,
                        null,
                        null
                );

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateEntityFromDTO(customerUpdateDTO, customer);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), customerUpdateDTO);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(customer.getSlug(), savedValue.getSlug());

                verify(customerRepository, never()).existsBySlugIgnoringTenant(any());
            }

            // legalname
            @Test
            @DisplayName("deve checar o legal name na mudança")
            void shouldCheckLegalNameWhenChanged() {
                CustomerUpdateDTO dto = new CustomerUpdateDTO(
                        null,
                        null,
                        "legal name exemple",
                        null,
                        null,
                        null
                );

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                doNothing().when(customerRequestMapper).updateEntityFromDTO(dto, customer);
                when(customerRepository.existsByLegalNameIgnoringTenant(dto.legalName())).thenReturn(false);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).existsByLegalNameIgnoringTenant(dto.legalName());

                // quem grava o nome legal na entidade é o mapper
                verify(customerRequestMapper, times(1)).updateEntityFromDTO(dto, customer);
                verify(customerRepository, times(1)).save(customer);
            }

            @Test
            @DisplayName("não deve checar o legal name quando ele for igual ao atual")
            void shouldNotCheckLegalNameWhenSameAsCurrent() {
                CustomerUpdateDTO dto = new CustomerUpdateDTO(
                        null,
                        null,
                        customer.getLegalName(),
                        null,
                        null,
                        null
                );

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), dto);

                assertNotNull(result);

                verify(customerRepository, never()).existsByLegalNameIgnoringTenant(any());

                verify(customerRequestMapper, times(1)).updateEntityFromDTO(dto, customer);
                verify(customerRepository, times(1)).save(customer);
            }

            // email
            @Test
            @DisplayName("deve normalizar e atualizar o email quando a mudança for disponível")
            void shouldLowercaseAndUpdateEmailWhenChangedAndAvailable() {
                CustomerUpdateDTO dto = new CustomerUpdateDTO(
                        null,
                        null,
                        null,
                        "CONTACT@gmail.com ",
                        null,
                        null
                );

                String normalizeEmail = "contact@gmail.com";

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactEmailIgnoringTenant(normalizeEmail)).thenReturn(false);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(normalizeEmail, savedValue.getContactEmail());

                verify(customerRepository, times(1)).existsByContactEmailIgnoringTenant(normalizeEmail);
                verify(customerRequestMapper, times(1)).updateEntityFromDTO(dto, customer);
                verify(customerRepository, times(1)).save(customer);
            }

            @Test
            @DisplayName("não deve checar o email quando for diferente apenas pela caixa")
            void shouldNotCheckEmailWhenItDiffersOnlyByCase() {
                CustomerUpdateDTO dto = new CustomerUpdateDTO(
                        null,
                        null,
                        null,
                        "ConTato@RotaUni.COM.br",
                        null,
                        null
                );

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), dto);

                assertNotNull(result);

                // o email atual é mantido, sem a variação de caixa enviada
                assertEquals("contato@rotauni.com.br", customer.getContactEmail());

                verify(customerRepository, never()).existsByContactEmailIgnoringTenant(any());
                verify(customerRepository, times(1)).save(customer);
            }

            // telefone
            @Test
            @DisplayName("deve normalizar e atualizar o telefone quando a mudança for disponível")
            void shouldNormalizeAndUpdateTelephoneWhenChangedAndAvailable() {
                CustomerUpdateDTO dto = new CustomerUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        "(75) 9 7777-6666",
                        null
                );

                String normalizedTelephone = "+5575977776666";

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactTelephoneIgnoringTenant(normalizedTelephone)).thenReturn(false);
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(normalizedTelephone, savedValue.getContactTelephone());

                verify(customerRepository, times(1)).existsByContactTelephoneIgnoringTenant(normalizedTelephone);
                verify(customerRequestMapper, times(1)).updateEntityFromDTO(dto, customer);
            }

            @Test
            @DisplayName("não deve checar o telefone quando ele normalizado for igual ao atual")
            void shouldNotCheckTelephoneWhenNormalizedTelephoneIsSameAsCurrent() {
                // formato em que o telefone é gravado no banco
                customer.setContactTelephone("+5575988887777");

                CustomerUpdateDTO dto = new CustomerUpdateDTO(
                        null,
                        null,
                        null,
                        null,
                        "(75) 9 8888-7777",
                        null
                );

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);
                when(customerResponseMapper.toDTO(customer)).thenReturn(customerOperationDataResponseDTO);

                CustomerOperationDataResponseDTO result = customerService.updateCustomer(customer.getId(), dto);

                assertNotNull(result);

                assertEquals("+5575988887777", customer.getContactTelephone());

                verify(customerRepository, never()).existsByContactTelephoneIgnoringTenant(any());
                verify(customerRepository, times(1)).save(customer);
            }
        }
        
        @Nested
        class failureCases {

            @Test
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerService.updateCustomer(customer.getId(), customerUpdateDTO));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            void shouldThrowCustomerInactiveExceptionWhenCustomerIsInactive() {
                customer.setStatus(GeneralStatus.INACTIVE);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));

                CustomerInactiveException ex = assertThrows(CustomerInactiveException.class, () -> customerService.updateCustomer(customer.getId(), customerUpdateDTO));

                assertEquals("Não é possível realizar essa operação pois o customer está inativo no sistema", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo slug já estiver em uso")
            void shouldThrowDuplicateResourceExceptionWhenSlugIsInUse() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsBySlugIgnoringTenant("rota-academica")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.updateCustomer(customer.getId(), customerUpdateDTO));

                assertEquals("Customer com esse slug já existe no sistema", ex.getMessage());

                // o valor atual não é alterado
                assertEquals("rota-universitaria", customer.getSlug());

                verify(customerRepository, times(1)).existsBySlugIgnoringTenant("rota-academica");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo nome legal já estiver em uso")
            void shouldThrowDuplicateResourceExceptionWhenLegalNameIsInUse() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByLegalNameIgnoringTenant("Rota Acadêmica Transportes LTDA")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.updateCustomer(customer.getId(), customerUpdateDTO));

                assertEquals("Customer com esse nome legal já existe no sistema", ex.getMessage());

                // o valor atual não é alterado
                assertEquals("Rota Universitária Transportes LTDA", customer.getLegalName());

                verify(customerRepository, times(1)).existsByLegalNameIgnoringTenant("Rota Acadêmica Transportes LTDA");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo email de contato já estiver em uso")
            void shouldThrowDuplicateResourceExceptionWhenEmailIsInUse() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactEmailIgnoringTenant("contato@rotaacademica.com.br")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.updateCustomer(customer.getId(), customerUpdateDTO));

                assertEquals("Customer com esse email de contato já existe no sistema", ex.getMessage());

                // o valor atual não é alterado
                assertEquals("contato@rotauni.com.br", customer.getContactEmail());

                verify(customerRepository, times(1)).existsByContactEmailIgnoringTenant("contato@rotaacademica.com.br");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo telefone de contato já estiver em uso")
            void shouldThrowDuplicateResourceExceptionWhenTelephoneIsInUse() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(customerRepository.existsByContactTelephoneIgnoringTenant("+5575977776666")).thenReturn(true);

                DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> customerService.updateCustomer(customer.getId(), customerUpdateDTO));

                assertEquals("Customer com esse telefone de contato já existe no sistema", ex.getMessage());

                // o valor atual não é alterado
                assertEquals("75988887777", customer.getContactTelephone());

                verify(customerRepository, times(1)).existsByContactTelephoneIgnoringTenant("+5575977776666");
                verify(customerRepository, never()).save(any());
                verifyNoInteractions(customerRequestMapper, customerResponseMapper);
            }
        }
    }

    @Nested
    class updateCustomerPlan {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve crar a operação sensível e retornar a response dela")
            void shouldCreateSensitiveOperationAndReturnResponse() {
                String expectedMsg = "Verifique o e-mail de aprovação para concluir a operação";

                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, changeCustomerPlanPayload)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.updateCustomerPlan(changeCustomerPlanPayload);

                assertNotNull(result);

                assertEquals(sensitiveOperation.getId(), result.id());
                assertEquals(sensitiveOperation.getSensitiveOperationStatus(), result.sensitiveOperationStatus());
                assertEquals(expectedMsg, result.message());
                assertEquals(sensitiveOperation.getExpiresAt(), result.expiresAt());

                verify(customerRepository, times(1)).findByCnpj(changeCustomerPlanPayload.cnpj());
                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);
                verify(sensitiveOperationService, times(1)).createSensitiveOperationAuthorization(admEmail, changeCustomerPlanPayload);
                
            }

            @Test
            @DisplayName("deve buscar o customer pelo cnpj normalizado")
            void shouldLookUpCustomerByNormalizedCnpj() {
                ChangeCustomerPlanPayload dto = new ChangeCustomerPlanPayload("12.345.678/0001-95", CustomerPlan.ULTIMATE);

                String normalizeCnpj = "12345678000195";

                when(customerRepository.findByCnpj(normalizeCnpj)).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, dto)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.updateCustomerPlan(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).findByCnpj(normalizeCnpj);
            }

            @Test
            @DisplayName("deve consumir a permissão (setup) com o email do user autenticado já normalizado")
            void shouldConsumePermissionWithNormalizedAuthenticatedEmail() {
                String unnormalizedEmail = " aDM@gmaiL.com ";

                SecurityContextHolder.getContext().setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                unnormalizedEmail,
                                null,
                                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
                );

                String expectedNormalizedEmail = "adm@gmail.com";

                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(expectedNormalizedEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(expectedNormalizedEmail, changeCustomerPlanPayload)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.updateCustomerPlan(changeCustomerPlanPayload);

                assertNotNull(result);

                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(expectedNormalizedEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);

            }

            @Test
            @DisplayName("deve criar a autorização com o email e o payload")
            void shouldCreateAuthorizationWithEmailAndPayload() {
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, changeCustomerPlanPayload)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.updateCustomerPlan(changeCustomerPlanPayload);

                assertNotNull(result);

                verify(sensitiveOperationService, times(1)).createSensitiveOperationAuthorization(admEmail, changeCustomerPlanPayload);
            }

            @Test
            @DisplayName("não deve mudar o plano de imediato quando requisitado ")
            void shouldNotChangePlanWhenRequesting() {
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, changeCustomerPlanPayload)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.updateCustomerPlan(changeCustomerPlanPayload);

                assertNotNull(result);

                assertEquals(CustomerPlan.LITE, customer.getPlan());
            }
        }
        
        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerService.updateCustomerPlan(changeCustomerPlanPayload));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer estiver inativo")
            void shouldThrowCustomerInactiveExceptionWhenCustomerIsInactive() {
                customer.setStatus(GeneralStatus.INACTIVE);

                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));

                CustomerInactiveException ex = assertThrows(CustomerInactiveException.class, () -> customerService.updateCustomerPlan(changeCustomerPlanPayload));

                assertEquals("Não é possível modificar o plano de um customer inativo no sistema", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo plano for igual ao atual")
            void shouldThrowBusinessRuleExceptionWhenPlanIsTheSame() {
                ChangeCustomerPlanPayload dto = new ChangeCustomerPlanPayload(customer.getCnpj(), customer.getPlan());

                when(customerRepository.findByCnpj(dto.cnpj())).thenReturn(Optional.of(customer));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> customerService.updateCustomerPlan(dto));

                assertEquals(BusinessErrorCode.DUPLICATE_CUSTOMER_PLAN, ex.getErrorCode());

                verifyNoMoreInteractions(customerRepository);

                // a permissão não é consumida à toa
                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o novo plano for menor que o atual")
            void shouldThrowPlanDowngradeNotAllowedWhenNewPlanIsLower() {
                customer.setPlan(CustomerPlan.ULTIMATE);

                ChangeCustomerPlanPayload dto = new ChangeCustomerPlanPayload(customer.getCnpj(), CustomerPlan.PRO);

                when(customerRepository.findByCnpj(dto.cnpj())).thenReturn(Optional.of(customer));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> customerService.updateCustomerPlan(dto));

                assertEquals(BusinessErrorCode.PLAN_DOWNGRADE_NOT_ALLOWED, ex.getErrorCode());

                verifyNoMoreInteractions(customerRepository);

                // a permissão não é consumida à toa
                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve propagar a exception e não criar a operação quando o user não tiver a permissão sensível")
            void shouldPropagateExceptionWhenSensitivePermissionIsMissing() {
                ReauthenticationRequiredException permissionError = new ReauthenticationRequiredException("AUTHENTICATED REQUIRED");

                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                doThrow(permissionError).when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CHANGE_CUSTOMER_PLAN);

                ReauthenticationRequiredException ex = assertThrows(ReauthenticationRequiredException.class, () -> customerService.updateCustomerPlan(changeCustomerPlanPayload));

                assertSame(permissionError, ex);

                assertEquals(CustomerPlan.LITE, customer.getPlan());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(sensitiveOperationService);
            }
        }
    }

    @Nested
    class requestCustomerActivation {

        @BeforeEach
        void setUp() {
            customerChangeStatusDTO = new CustomerChangeStatusDTO(customer.getCnpj(), GeneralStatus.ACTIVE);

            customer.setStatus(GeneralStatus.INACTIVE);
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve criar a operação sensível e retornar a resposta correspondente")
            void shouldCreateSensitiveOperationAndReturnResponse() {
                String expectedMsg = "Verifique o e-mail de aprovação para concluir a operação";

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerActivation(customerChangeStatusDTO);

                assertNotNull(result);

                assertEquals(sensitiveOperation.getId(), result.id());
                assertEquals(sensitiveOperation.getSensitiveOperationStatus(), result.sensitiveOperationStatus());
                assertEquals(expectedMsg, result.message());
                assertEquals(sensitiveOperation.getExpiresAt(), result.expiresAt());

                verify(customerRepository, times(1)).findByCnpj(customerChangeStatusDTO.cnpj());
                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);
                verify(sensitiveOperationService, times(1)).createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO);
            }

            @Test
            @DisplayName("deve consumir a permissão (setup) de aivação")
            void shouldConsumeActivatePermission() {
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerActivation(customerChangeStatusDTO);

                assertNotNull(result);

                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);
            }

            @Test
            @DisplayName("deve buscar o customer pelo cnpj normalizado")
            void shouldLookUpCustomerByNormalizedCnpj() {
                CustomerChangeStatusDTO dto = new CustomerChangeStatusDTO("12.345.678/0001-95", GeneralStatus.ACTIVE);

                String normalizeCnpj = "12345678000195";

                when(customerRepository.findByCnpj(normalizeCnpj)).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, dto)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerActivation(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).findByCnpj(normalizeCnpj);
                
            }

            @Test
            @DisplayName("não deve mudar o status do customer de imeditado quando requisitado")
            void shouldNotChangeCustomerStatusWhenRequesting() {
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerActivation(customerChangeStatusDTO);

                assertNotNull(result);

                // status n deve mudar de imediato
                assertEquals(GeneralStatus.INACTIVE, customer.getStatus());
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("")
            void shouldThrowDomainValidationExceptionWhenStatusIsInactive() {
                customerChangeStatusDTO = new CustomerChangeStatusDTO(customer.getCnpj(), GeneralStatus.INACTIVE);

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerService.requestCustomerActivation(customerChangeStatusDTO));
                
                assertEquals("Não é possível prosseguir, o status informado é inválido.", ex.getMessage());
                
                verifyNoInteractions(customerRepository, setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerService.requestCustomerActivation(customerChangeStatusDTO));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer já estiver ativo")
            void shouldThrowDomainValidationExceptionWhenCustomerIsAlreadyActive() {
                customer.setStatus(GeneralStatus.ACTIVE);

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerService.requestCustomerActivation(customerChangeStatusDTO));

                assertEquals("Não é possível prosseguir, o customer já está ativo", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                // a permissão não é consumida à toa
                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer não tiver uma city vinculada")
            void shouldThrowDomainValidationExceptionWhenCustomerHasNoCity() {
                customer.setCity(null);

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerService.requestCustomerActivation(customerChangeStatusDTO));

                assertEquals("O Customer precisa obrigatoriamente de uma city vinculada", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                // a permissão não é consumida à toa
                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve propagar a exception e não criar a operação quando o user não tiver a permissão sensível")
            void shouldPropagateExceptionWhenSensitivePermissionIsMissing() {
                ReauthenticationRequiredException permissionError = new ReauthenticationRequiredException("AUTHENTICATED REQUIRED");

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doThrow(permissionError).when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_ACTIVATE);

                ReauthenticationRequiredException ex = assertThrows(ReauthenticationRequiredException.class, () -> customerService.requestCustomerActivation(customerChangeStatusDTO));

                assertSame(permissionError, ex);

                assertEquals(GeneralStatus.INACTIVE, customer.getStatus());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(sensitiveOperationService);
            }
        }
    }

    @Nested
    class requestCustomerDeactivation {

        @BeforeEach
        void setUp() {
            customer.setStatus(GeneralStatus.ACTIVE);
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve criar a operação sensível e retornar a resposta")
            void shouldCreateSensitiveOperationAndReturnResponse() {
                String expectedMsg = "Verifique o e-mail de aprovação para concluir a operação";

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerDeactivation(customerChangeStatusDTO);

                assertNotNull(result);

                assertEquals(sensitiveOperation.getId(), result.id());
                assertEquals(sensitiveOperation.getSensitiveOperationStatus(), result.sensitiveOperationStatus());
                assertEquals(expectedMsg, result.message());
                assertEquals(sensitiveOperation.getExpiresAt(), result.expiresAt());

                verify(customerRepository, times(1)).findByCnpj(customerChangeStatusDTO.cnpj());
                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);
                verify(sensitiveOperationService, times(1)).createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO);

            }

            @Test
            @DisplayName("deve consumir a permisssão (setup) de desativação")
            void shouldConsumeDeactivatePermission() {
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerDeactivation(customerChangeStatusDTO);

                assertNotNull(result);

                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);

            }

            @Test
            @DisplayName("deve buscar o customer pelo cnpj já normalizado")
            void shouldLookUpCustomerByNormalizedCnpj() {
                CustomerChangeStatusDTO dto = new CustomerChangeStatusDTO(" 12.345.678/0001-95", GeneralStatus.INACTIVE);

                String normalizeCnpj = "12345678000195";

                when(customerRepository.findByCnpj(normalizeCnpj)).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, dto)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerDeactivation(dto);

                assertNotNull(result);

                verify(customerRepository, times(1)).findByCnpj(normalizeCnpj);
            }

            @Test
            @DisplayName("garante que o status não deve mudar de imediato quando requisitado")
            void shouldNotChangeCustomerStatusWhenRequesting() {
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doNothing().when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);
                when(sensitiveOperationService.createSensitiveOperationAuthorization(admEmail, customerChangeStatusDTO)).thenReturn(sensitiveOperationAuthorizationResult);

                SensitiveOperationResponseDTO result = customerService.requestCustomerDeactivation(customerChangeStatusDTO);

                assertNotNull(result);

                // status nao deve mudar
                assertEquals(GeneralStatus.ACTIVE, customer.getStatus());
            }

        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o status informado for ACTIVE")
            void shouldThrowDomainValidationExceptionWhenStatusIsActive() {
                customerChangeStatusDTO = new CustomerChangeStatusDTO(customer.getCnpj(), GeneralStatus.ACTIVE);

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerService.requestCustomerDeactivation(customerChangeStatusDTO));

                assertEquals("Não é possível prosseguir, o status informado é inválido.", ex.getMessage());

                verifyNoInteractions(customerRepository, setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerService.requestCustomerDeactivation(customerChangeStatusDTO));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer já estiver inativo")
            void shouldThrowCustomerInactiveExceptionWhenCustomerIsAlreadyInactive() {
                customer.setStatus(GeneralStatus.INACTIVE);

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                CustomerInactiveException ex = assertThrows(CustomerInactiveException.class, () -> customerService.requestCustomerDeactivation(customerChangeStatusDTO));

                assertEquals("Não é possível prosseguir, o customer informado já está inativo.", ex.getMessage());

                verifyNoMoreInteractions(customerRepository);

                // a permissão não é consumida à toa
                verifyNoInteractions(setupAuthenticationService, sensitiveOperationService);
            }

            @Test
            @DisplayName("deve propagar a exception e não criar a operação quando o user não tiver a permissão sensível")
            void shouldPropagateExceptionWhenSensitivePermissionIsMissing() {
                ReauthenticationRequiredException permissionError = new ReauthenticationRequiredException("AUTHENTICATED REQUIRED");

                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                doThrow(permissionError).when(setupAuthenticationService).consumeSensitiveOperationPermission(admEmail, SensitiveOperationType.CUSTOMER_DEACTIVATED);

                ReauthenticationRequiredException ex = assertThrows(ReauthenticationRequiredException.class, () -> customerService.requestCustomerDeactivation(customerChangeStatusDTO));

                assertSame(permissionError, ex);

                assertEquals(GeneralStatus.ACTIVE, customer.getStatus());

                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(sensitiveOperationService);
            }
        }

    }
}
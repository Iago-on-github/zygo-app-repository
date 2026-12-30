package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.DuplicateResourceException;
import com.travel_system.backend_app.interfaces.mappers.CityRequestMapper;
import com.travel_system.backend_app.interfaces.mappers.response.CityResponseMapper;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.dtos.request.CityRequestDTO;
import com.travel_system.backend_app.model.dtos.request.UpdateStatusDTO;
import com.travel_system.backend_app.model.dtos.response.CityResponseDTO;
import com.travel_system.backend_app.exceptions.BusinessRuleException;
import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.model.enums.BusinessErrorCode;
import com.travel_system.backend_app.model.enums.CitySize;
import com.travel_system.backend_app.model.enums.ClientSector;
import com.travel_system.backend_app.model.enums.CustomerPlan;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.Shift;
import com.travel_system.backend_app.repository.CityRepository;
import com.travel_system.backend_app.repository.CustomerRepository;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CityServiceTest {

    @BeforeEach
    void setUp() {
        city = new City(
                LocalDate.now().minusDays(10),
                LocalDate.now().minusDays(30),
                GeneralStatus.ACTIVE,
                CitySize.CITY,
                "Salvador",
                UUID.randomUUID()
        );

        customer = new Customer(
                UUID.randomUUID(),
                "Universidade do Centro",
                "universidade-centro",
                "Universidade do Centro LTDA",
                "12345678000190",
                "contato@universidadecentro.com",
                "71999998888",
                GeneralStatus.ACTIVE,
                city,
                ClientSector.PRIVATE_CLIENT,
                "https://cdn.exemplo.com/customers/universidade-centro.png",
                null,
                null,
                null,
                false,
                true,
                LocalDate.now().minusDays(30),
                30,
                30,
                7,
                CustomerPlan.LITE,
                new HashSet<>(Set.of(Shift.MORNING, Shift.NIGHT)),
                new HashSet<>(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)),
                "America/Sao_Paulo",
                true,
                Instant.now().minus(30, ChronoUnit.DAYS),
                Instant.now().minus(1, ChronoUnit.DAYS)
        );

        cityResponseDTO = new CityResponseDTO(
                city.getId(),
                city.getName(),
                city.getSize(),
                city.getStatus(),
                Set.of(customer.getId())
        );
    }

    @InjectMocks
    private CityService cityService;

    @Mock
    private CityRepository cityRepository;
    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CityRequestMapper cityRequestMapper;
    @Mock
    private CityResponseMapper cityResponseMapper;

    private City city;
    private Customer customer;

    private CityResponseDTO cityResponseDTO;
    
    @Nested 
    class getAllCities {

        @Test
        void shouldReturnAllCitiesMapped() {
            when(cityRepository.findAll()).thenReturn(List.of(city));
            when(cityResponseMapper.toDTO(city)).thenReturn(cityResponseDTO);

            List<CityResponseDTO> result = cityService.getAllCities();
            
            assertNotNull(result);
            
            assertEquals(city.getId(), result.getFirst().id());
            
            verify(cityRepository, times(1)).findAll();
            verify(cityResponseMapper, times(1)).toDTO(city);
        }

        @Test
        void shouldReturnEmptyListWhenThereAreNoCities() {
            when(cityRepository.findAll()).thenReturn(List.of());

            List<CityResponseDTO> result = cityService.getAllCities();

            assertNotNull(result);

            assertTrue(result.isEmpty());

            verify(cityRepository, times(1)).findAll();

            verifyNoInteractions(cityResponseMapper);
        }
    }

    @Nested
    class getCityById {

        @Test
        void shouldReturnCityWhenIdExists() {
            when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));
            when(cityResponseMapper.toDTO(city)).thenReturn(cityResponseDTO);

            CityResponseDTO result = cityService.getCityById(city.getId());
            
            assertNotNull(result);
            assertEquals(city.getId(), result.id());
            
            verify(cityRepository, times(1)).findById(city.getId());
            verify(cityResponseMapper, times(1)).toDTO(city);
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenCityDoesNotExist() {
            when(cityRepository.findById(city.getId())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> cityService.getCityById(city.getId()));

            assertEquals("City não encontrada pelo id: " + city.getId(), ex.getMessage());

            verify(cityRepository, times(1)).findById(city.getId());

            verifyNoInteractions(cityResponseMapper);
        }
    }
    
    @Nested
    class getCitiesByStatus {
        
        private static Stream<Arguments> statusProvider() {
            return Stream.of(
                    Arguments.of(GeneralStatus.ACTIVE),
                    Arguments.of(GeneralStatus.INACTIVE)
            );
        }
        
        @ParameterizedTest
        @MethodSource("statusProvider")
        void shouldReturnCitiesWithGivenStatus(GeneralStatus status) {
            city.setStatus(status);

            cityResponseDTO = new CityResponseDTO(city.getId(), city.getName(), city.getSize(), city.getStatus(), Set.of(customer.getId()));
            
            when(cityRepository.findByStatus(status)).thenReturn(List.of(city));
            when(cityResponseMapper.toDTO(city)).thenReturn(cityResponseDTO);

            List<CityResponseDTO> result = cityService.getCitiesByStatus(status);
            
            assertNotNull(result);
            
            assertEquals(city.getStatus(), result.getFirst().status());
            
            verify(cityRepository, times(1)).findByStatus(status);
            verify(cityResponseMapper, times(1)).toDTO(city);
        }

        @Test
        @DisplayName("deve considerar 'active' como padrão para status nulos vindo do parâmetro")
        void shouldDefaultToActiveStatusWhenStatusIsNull() {
            when(cityRepository.findByStatus(GeneralStatus.ACTIVE)).thenReturn(List.of(city));
            when(cityResponseMapper.toDTO(city)).thenReturn(cityResponseDTO);

            List<CityResponseDTO> result = cityService.getCitiesByStatus(null);

            assertNotNull(result);

            assertEquals(city.getStatus(), result.getFirst().status());

            verify(cityRepository, times(1)).findByStatus(GeneralStatus.ACTIVE);
            verify(cityResponseMapper, times(1)).toDTO(city);
        }

        @Test
        void shouldReturnEmptyListWhenNoCitiesMatch() {
            when(cityRepository.findByStatus(city.getStatus())).thenReturn(List.of());

            List<CityResponseDTO> result = cityService.getCitiesByStatus(city.getStatus());

            assertTrue(result.isEmpty());

            verify(cityRepository, times(1)).findByStatus(city.getStatus());

            verifyNoInteractions(cityResponseMapper);
        }
    }
    
    @Nested
    class createCity {
    /*
    * aqui o mapper é responsável por tudo. Só precsa garantir que realmente está passando pelo repo e pelo mapper
    * corretamente
    * */

        CityRequestDTO requestDTO;

        @BeforeEach
        void setUp() {
            requestDTO = new CityRequestDTO("New City Exemple", CitySize.CITY);
        }

        @Test
        @DisplayName("garante que o resultado do mapeamento esteja sendo salvo e retornado corretamente")
        void shouldMapSaveAndReturnCity() {
            when(cityRequestMapper.toEntity(requestDTO)).thenReturn(city);
            when(cityRepository.save(city)).thenReturn(city);
            when(cityResponseMapper.toDTO(city)).thenReturn(cityResponseDTO);

            CityResponseDTO result = cityService.createCity(requestDTO);

            assertNotNull(result);

            verify(cityRequestMapper, times(1)).toEntity(requestDTO);
            verify(cityRepository, times(1)).save(city);
            verify(cityResponseMapper, times(1)).toDTO(city);
        }
    }

    @Nested
    class addCustomer {

        @Test
        @DisplayName("deve vincular um customer sem cidade à cidade informada")
        void shouldLinkCustomerWithoutCityToCity() {
            customer.setCity(null);

            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));

            cityService.addCustomer(city.getId(), customer.getId());

            assertEquals(city, customer.getCity());
            assertTrue(city.getCustomers().contains(customer));

            verify(customerRepository, times(1)).findById(customer.getId());
            verify(cityRepository, times(1)).findById(city.getId());
            verifyNoMoreInteractions(customerRepository, cityRepository);
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowEntityNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
                        () -> cityService.addCustomer(city.getId(), customer.getId()));

                assertEquals("Customer não encontrado pelo Id: " + customer.getId(), ex.getMessage());

                assertTrue(city.getCustomers().isEmpty());

                verify(customerRepository, times(1)).findById(customer.getId());
                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(cityRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer já estiver vinculado a uma cidade")
            void shouldThrowBusinessRuleExceptionWhenCustomerAlreadyHasCity() {
                City currentCity = customer.getCity();

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                        () -> cityService.addCustomer(city.getId(), customer.getId()));

                assertEquals(BusinessErrorCode.RESOURCE_LINK_LIMIT_REACHED, ex.getErrorCode());
                assertEquals(BusinessErrorCode.RESOURCE_LINK_LIMIT_REACHED.getMessage(), ex.getMessage());

                assertEquals(currentCity, customer.getCity());
                assertTrue(city.getCustomers().isEmpty());

                verify(customerRepository, times(1)).findById(customer.getId());
                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(cityRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando a cidade não existir")
            void shouldThrowEntityNotFoundExceptionWhenCityDoesNotExist() {
                customer.setCity(null);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(cityRepository.findById(city.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
                        () -> cityService.addCustomer(city.getId(), customer.getId()));

                assertEquals("City não encontrada pelo id: " + city.getId(), ex.getMessage());

                assertNull(customer.getCity());
                assertTrue(city.getCustomers().isEmpty());

                verify(customerRepository, times(1)).findById(customer.getId());
                verify(cityRepository, times(1)).findById(city.getId());
                verifyNoMoreInteractions(customerRepository, cityRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer já estiver na lista de customers da cidade")
            void shouldThrowBusinessRuleExceptionWhenCustomerIsAlreadyInCityList() {
                // estado inconsistente: um customer sem cidade, mas já presente na lista da cidade
                customer.setCity(null);
                city.getCustomers().add(customer);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                        () -> cityService.addCustomer(city.getId(), customer.getId()));

                assertEquals(BusinessErrorCode.RESOURCE_ALREADY_LINKED, ex.getErrorCode());
                assertEquals(BusinessErrorCode.RESOURCE_ALREADY_LINKED.getMessage(), ex.getMessage());

                assertNull(customer.getCity());
                assertEquals(1, city.getCustomers().size());

                verify(customerRepository, times(1)).findById(customer.getId());
                verify(cityRepository, times(1)).findById(city.getId());
                verifyNoMoreInteractions(customerRepository, cityRepository);
            }
        }
    }

    @Nested
    class removeCustomer {

        @Test
        void shouldUnlinkInactiveCustomerFromCity() {
            customer.setStatus(GeneralStatus.INACTIVE);
            city.addCustomer(customer);

            when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
            when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));

            cityService.removeCustomer(city.getId(), customer.getId());

            assertNull(customer.getCity());
            assertTrue(city.getCustomers().isEmpty());

            verify(customerRepository, times(1)).findById(customer.getId());
            verify(cityRepository, times(1)).findById(city.getId());
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowEntityNotFoundExceptionWhenCustomerDoesNotExist() {
                when(customerRepository.findById(customer.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
                        () -> cityService.removeCustomer(city.getId(), customer.getId()));

                assertEquals("Customer não encontrado pelo Id: " + customer.getId(), ex.getMessage());

                verify(customerRepository, times(1)).findById(customer.getId());
                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(cityRepository);
            }

            @Test
            @DisplayName("não deve desvincular um customer ativo")
            void shouldThrowDomainValidationExceptionWhenCustomerIsActive() {
                customer.setStatus(GeneralStatus.ACTIVE);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));

                DomainValidationException ex = assertThrows(DomainValidationException.class,
                        () -> cityService.removeCustomer(city.getId(), customer.getId()));

                assertEquals("Não é possível realizar o desvínculo de um Customer ativo", ex.getMessage());

                assertEquals(city, customer.getCity());

                verify(customerRepository, times(1)).findById(customer.getId());
                verifyNoMoreInteractions(customerRepository);

                verifyNoInteractions(cityRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando a cidade não existir")
            void shouldThrowEntityNotFoundExceptionWhenCityDoesNotExist() {
                customer.setStatus(GeneralStatus.INACTIVE);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(cityRepository.findById(city.getId())).thenReturn(Optional.empty());

                EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
                        () -> cityService.removeCustomer(city.getId(), customer.getId()));

                assertEquals("City não encontrada pelo id: " + city.getId(), ex.getMessage());

                assertEquals(city, customer.getCity());

                verify(customerRepository, times(1)).findById(customer.getId());
                verify(cityRepository, times(1)).findById(city.getId());
                verifyNoMoreInteractions(customerRepository, cityRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer não possuir cidade")
            void shouldThrowDomainValidationExceptionWhenCustomerHasNoCity() {
                customer.setStatus(GeneralStatus.INACTIVE);
                customer.setCity(null);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));

                DomainValidationException ex = assertThrows(DomainValidationException.class,
                        () -> cityService.removeCustomer(city.getId(), customer.getId()));

                assertEquals("O Customer " + customer.getId() + " não pertence à cidade " + city.getId(), ex.getMessage());

                assertNull(customer.getCity());

                verify(customerRepository, times(1)).findById(customer.getId());
                verify(cityRepository, times(1)).findById(city.getId());
                verifyNoMoreInteractions(customerRepository, cityRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer pertencer a outra cidade")
            void shouldThrowDomainValidationExceptionWhenCustomerBelongsToAnotherCity() {
                City anotherCity = new City(
                        LocalDate.now().minusDays(5),
                        LocalDate.now().minusDays(20),
                        GeneralStatus.ACTIVE,
                        CitySize.TOWN,
                        "Feira de Santana",
                        UUID.randomUUID()
                );

                customer.setStatus(GeneralStatus.INACTIVE);
                anotherCity.addCustomer(customer);

                when(customerRepository.findById(customer.getId())).thenReturn(Optional.of(customer));
                when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));

                DomainValidationException ex = assertThrows(DomainValidationException.class,
                        () -> cityService.removeCustomer(city.getId(), customer.getId()));

                assertEquals("O Customer " + customer.getId() + " não pertence à cidade " + city.getId(), ex.getMessage());

                // o vínculo com a outra cidade deve permanecer intacto
                assertEquals(anotherCity, customer.getCity());
                assertTrue(anotherCity.getCustomers().contains(customer));

                verify(customerRepository, times(1)).findById(customer.getId());
                verify(cityRepository, times(1)).findById(city.getId());
                verifyNoMoreInteractions(customerRepository, cityRepository);
            }
        }
    }

    @Nested
    class updateCityStatus {

        @ParameterizedTest
        @EnumSource(GeneralStatus.class)
        @DisplayName("deve mudar o status quando o atual status da city for o oposto do status da request")
        void shouldChangeCityStatusWhenCurrentlyHasOppositeStatus(GeneralStatus newStatus) {
            if (newStatus == GeneralStatus.ACTIVE) {
                city.setStatus(GeneralStatus.INACTIVE);
            } else {
                city.setStatus(GeneralStatus.ACTIVE);
            }

            when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));
            when(cityRepository.save(city)).thenReturn(city);
            
            cityService.updateCityStatus(city.getId(), new UpdateStatusDTO(newStatus));

            ArgumentCaptor<City> cityArgCaptor = ArgumentCaptor.forClass(City.class);
            verify(cityRepository, times(1)).save(cityArgCaptor.capture());
            
            assertEquals(newStatus, cityArgCaptor.getValue().getStatus());
            
            verify(cityRepository, times(1)).findById(city.getId());
        }

        @Test
        void shouldThrowEntityNotFoundExceptionWhenCityDoesNotExist() {
            when(cityRepository.findById(city.getId())).thenReturn(Optional.empty());

            EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () -> cityService.updateCityStatus(city.getId(), new UpdateStatusDTO(GeneralStatus.INACTIVE)));

            assertEquals("City não encontrada pelo id: " + city.getId(), ex.getMessage());

            verify(cityRepository, never()).save(any());

        }

        @ParameterizedTest
        @EnumSource(GeneralStatus.class)
        void shouldThrowDuplicateResourceExceptionWhenStatusIsAlreadyTheSame(GeneralStatus newStatus) {
            city.setStatus(newStatus);

            when(cityRepository.findById(city.getId())).thenReturn(Optional.of(city));

            DuplicateResourceException ex = assertThrows(DuplicateResourceException.class, () -> cityService.updateCityStatus(city.getId(), new UpdateStatusDTO(newStatus)));

            assertEquals("City já está com o status: " + newStatus, ex.getMessage());

            verify(cityRepository, never()).save(any());
        }
    }
}
package com.travel_system.backend_app.service.strategies.customer;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.events.CustomerActivateEvent;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.exceptions.PayloadNotFoundException;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.CustomerChangeStatusDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerActivateExecutorTest {

    @BeforeEach
    void setUp() {
        City city = new City(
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

        // desativado há 2 dias: ainda dentro dos 7d, com os usuários vinculados
        customer = new Customer(
                UUID.randomUUID(),
                "Rota Universitária",
                "rota-universitaria",
                "Rota Universitária Transportes LTDA",
                "11222333000181",
                "contato@rotauni.com.br",
                "75988887777",
                GeneralStatus.INACTIVE,
                city,
                ClientSector.PRIVATE_CLIENT,
                "https://cdn.exemplo.com/customers/rota-universitaria.png",
                address,
                Instant.now().minus(2, ChronoUnit.DAYS),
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

        operation = new SensitiveOperation(
                UUID.randomUUID(),
                SensitiveOperationType.CUSTOMER_ACTIVATE,
                "admin@gmail.com",
                "{\"cnpj\":\"11222333000181\",\"status\":\"ACTIVE\"}",
                "fake-verification-token-hash",
                SensitiveOperationStatus.APPROVED,
                Instant.now().plus(10, ChronoUnit.MINUTES),
                Instant.now(),
                null,
                null
        );

        customerChangeStatusDTO = new CustomerChangeStatusDTO(customer.getCnpj(), GeneralStatus.ACTIVE);

        customerActivateEvent = new CustomerActivateEvent(
                customer.getId(),
                List.of(UUID.randomUUID(), UUID.randomUUID()),
                customer.getContactEmail(),
                false,
                Instant.parse("2026-01-15T02:00:00Z")
        );
    }

    @InjectMocks
    private CustomerActivateExecutor customerActivateExecutor;

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private SensitiveOperation operation;
    private Customer customer;

    private CustomerActivateEvent customerActivateEvent;
    private CustomerChangeStatusDTO customerChangeStatusDTO;

    @Nested 
    class supports {

        @Test
        void shouldSupportCustomerActivateOperation() {
            assertEquals(SensitiveOperationType.CUSTOMER_ACTIVATE, customerActivateExecutor.supports());
        
            verifyNoMoreInteractions(customerRepository, customerTimeService, objectMapper, eventPublisher);
        }
    }
    
    @Nested
    class execute {
        
        @Nested
        @DisplayName("Cenários de sucesso para reativação dentro do prazo de 7d")
        class successReactivationOnTimeCases {

            @Test
            @DisplayName("deve reativar e limpar o deactivatedAt enquanto estiver dentro do período de tolerância")
            void shouldActivateAndClearDeactivatedAtWithinGracePeriod() throws JsonProcessingException {
                List<UUID> userIds = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(userAccountRepository.findAllUserProfileByCustomerId(customer.getId())).thenReturn(userIds);

                customerActivateExecutor.execute(operation);

                assertEquals(GeneralStatus.ACTIVE, customer.getStatus());
                assertNull(customer.getDeactivatedAt());

                // deve continuar como null
                assertNull(customer.getUsersUnlinkedAt());

                verify(objectMapper, times(1)).readValue(operation.getPayload(), CustomerChangeStatusDTO.class);
                verify(customerRepository, times(1)).findByCnpj(customerChangeStatusDTO.cnpj());
                verify(userAccountRepository, times(1)).findAllUserProfileByCustomerId(customer.getId());
            }

            @Test
            @DisplayName("deve publicar o evento com os usuários corretamente enquanto estiver dentro do período de tolerância ")
            void shouldPublishEventWithUsersWithinGracePeriod() throws JsonProcessingException {
                Instant now = Instant.now();
                List<UUID> userIds = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(userAccountRepository.findAllUserProfileByCustomerId(customer.getId())).thenReturn(userIds);
                when(customerTimeService.instant()).thenReturn(now);

                customerActivateExecutor.execute(operation);

                ArgumentCaptor<CustomerActivateEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerActivateEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                CustomerActivateEvent eventArgCaptorValue = eventArgCaptor.getValue();

                assertEquals(customer.getId(), eventArgCaptorValue.customerId());
                assertEquals(userIds, eventArgCaptorValue.userIds());
                assertEquals(customer.getContactEmail(), eventArgCaptorValue.customerContactEmail());
                assertFalse(eventArgCaptorValue.usersAlreadyUnlinked());
                assertEquals(now, eventArgCaptorValue.reactivateAt());

                verify(customerTimeService, times(1)).instant();
            }
        }

        @Nested
        @DisplayName("Cenários de sucesso para reatvação fora do prazo de 7d")
        class successReactivationAfterDeadlineCases {

            @BeforeEach
            void setUp() {
                customer.setUsersUnlinkedAt(Instant.now().minus(7, ChronoUnit.DAYS));
            }

            @Test
            @DisplayName("deve reaticar e manter o histórico de desativação após o desvínculo")
            void shouldActivateAndKeepDeactivationHistoryAfterUnlink() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                customerActivateExecutor.execute(operation);

                assertEquals(GeneralStatus.ACTIVE, customer.getStatus());

                assertNotNull(customer.getUsersUnlinkedAt());

                verify(objectMapper, times(1)).readValue(operation.getPayload(), CustomerChangeStatusDTO.class);
                verify(customerRepository, times(1)).findByCnpj(customerChangeStatusDTO.cnpj());
                
                verify(userAccountRepository, never()).findAllUserProfileByCustomerId(customer.getId());
            }

            @Test
            @DisplayName("deve publicar o evento sem os usuários após o desvínculo")
            void shouldPublishEventWithoutUsersAfterUnlink() throws JsonProcessingException {
                Instant now = Instant.now();

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);

                customerActivateExecutor.execute(operation);

                ArgumentCaptor<CustomerActivateEvent> eventArgCaptor = ArgumentCaptor.forClass(CustomerActivateEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                CustomerActivateEvent eventValue = eventArgCaptor.getValue();

                assertEquals(customer.getId(), eventValue.customerId());
                assertTrue(eventValue.userIds().isEmpty());
                assertEquals(customer.getContactEmail(), eventValue.customerContactEmail());
                assertTrue(eventValue.usersAlreadyUnlinked());
                assertEquals(now, eventValue.reactivateAt());

                verify(customerTimeService, times(1)).instant();
            }
        }

        @Nested
        @DisplayName("Cenários de sucesso geral do método de executor")
        class successGeneralCases {

            @Test
            @DisplayName("deve buscar o customer pelo cnpj normalizado")
            void shouldLookUpCustomerByNormalizedCnpj() throws JsonProcessingException {
                CustomerChangeStatusDTO dto = new CustomerChangeStatusDTO("12.345.678/0001-95", GeneralStatus.ACTIVE);

                String normalizedCnpj = "12345678000195";

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(dto);
                when(customerRepository.findByCnpj(normalizedCnpj)).thenReturn(Optional.of(customer));

                customerActivateExecutor.execute(operation);

                verify(customerRepository, times(1)).findByCnpj(normalizedCnpj);
            }

            @Test
            @DisplayName("deve publicar apenas um evento por reativação, dentro ou fora do prazo de 7d")
            void shouldPublishExactlyOneEvent() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                // dentro do prazo
                customerActivateExecutor.execute(operation);

                verify(eventPublisher, times(1)).publishEvent(any(CustomerActivateEvent.class));

                // fora do prazo
                clearInvocations(eventPublisher);
                customer.setStatus(GeneralStatus.INACTIVE);
                customer.setUsersUnlinkedAt(Instant.now().minus(7, ChronoUnit.DAYS));

                customerActivateExecutor.execute(operation);

                verify(eventPublisher, times(1)).publishEvent(any(CustomerActivateEvent.class));
            }
        }

        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o payload da operação for null")
            void shouldThrowPayloadNotFoundExceptionWhenPayloadIsNull() {
                operation.setPayload(null);

                PayloadNotFoundException ex = assertThrows(PayloadNotFoundException.class, () -> customerActivateExecutor.execute(operation));

                assertEquals("Payload de re-ativação do customer não encontrado para a operação sensível: " + operation.getId(), ex.getMessage());

                verifyNoInteractions(objectMapper, customerRepository, userAccountRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o payload não for um JSON válido, sem buscar o customer")
            void shouldThrowIllegalArgumentExceptionWhenPayloadIsInvalidJson() throws JsonProcessingException {
                operation.setPayload("payload-invalido");

                JsonProcessingException jsonError = new JsonParseException(null, "JSON inválido");

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenThrow(jsonError);

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> customerActivateExecutor.execute(operation));

                assertEquals("Ocorreu um erro durante a re-ativação do Customer: ", ex.getMessage());

                // a causa original deve ser preservada
                assertSame(jsonError, ex.getCause());

                verifyNoInteractions(customerRepository, userAccountRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerActivateExecutor.execute(operation));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);

                verifyNoInteractions(userAccountRepository, eventPublisher);
            }

            @Test
            @DisplayName("cobre o cenário onde o customer já foi ativado entre as etapas de solicitação e aprovação")
            void shouldThrowDomainValidationExceptionWhenCustomerIsAlreadyActive() throws JsonProcessingException {
                customer.setStatus(GeneralStatus.ACTIVE);

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerActivateExecutor.execute(operation));

                assertEquals("Não é possível prosseguir, o customer já está ativo", ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);

                // nenhum email deve ser disparado
                verifyNoInteractions(userAccountRepository, eventPublisher);
            }

            @Test
            @DisplayName("cobre o cenário onde o customer perde a city entre as etapas de solicitação e aprovação")
            void shouldThrowWhenCustomerLostCityBeforeApproval() throws JsonProcessingException {
                customer.setCity(null);

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerActivateExecutor.execute(operation));

                assertEquals("O Customer precisa obrigatoriamente de uma city vinculada", ex.getMessage());

                // o customer deve continuar inativo
                assertEquals(GeneralStatus.INACTIVE, customer.getStatus());
                assertNotNull(customer.getDeactivatedAt());

                verifyNoMoreInteractions(objectMapper, customerRepository);

                // nenhum email deve ser disparado
                verifyNoInteractions(userAccountRepository, eventPublisher);
            }
        }
    }
}
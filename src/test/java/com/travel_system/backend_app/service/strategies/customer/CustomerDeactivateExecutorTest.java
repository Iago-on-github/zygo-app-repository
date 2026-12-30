package com.travel_system.backend_app.service.strategies.customer;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.events.CloseOpenRabbitMQConnectionsEvent;
import com.travel_system.backend_app.events.CustomerDeactivatedEvent;
import com.travel_system.backend_app.exceptions.CustomerInactiveException;
import com.travel_system.backend_app.exceptions.CustomerNotFoundException;
import com.travel_system.backend_app.exceptions.PayloadNotFoundException;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.CustomerChangeStatusDTO;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.*;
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
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerDeactivateExecutorTest {

    @BeforeEach
    void setUp() {
        now = Instant.now();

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

        customer = new Customer(
                UUID.randomUUID(),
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

        operation = new SensitiveOperation(
                UUID.randomUUID(),
                SensitiveOperationType.CUSTOMER_DEACTIVATED,
                "admin@gmail.com",
                "{\"cnpj\":\"11222333000181\",\"status\":\"INACTIVE\"}",
                "fake-verification-token-hash",
                SensitiveOperationStatus.APPROVED,
                Instant.now().plus(10, ChronoUnit.MINUTES),
                Instant.now(),
                null,
                null
        );

        customerChangeStatusDTO = new CustomerChangeStatusDTO(customer.getCnpj(), GeneralStatus.INACTIVE);

        // campo injetado via @Value, que não é preenchido pelo @InjectMocks
        ReflectionTestUtils.setField(customerDeactivateExecutor, "deactivationGracePeriod", Duration.ofDays(7));
    }

    @InjectMocks
    private CustomerDeactivateExecutor customerDeactivateExecutor;

    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private InvitationRepository invitationRepository;
    @Mock
    private DriverRepository driverRepository;
    @Mock
    private StudentRepository studentRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private static final Duration deactivationGracePeriod = Duration.ofDays(7);

    private SensitiveOperation operation;
    private Customer customer;

    private CustomerChangeStatusDTO customerChangeStatusDTO;

    private Instant now;

    @Nested
    class supports {

        @Test
        void shouldSupportCustomerDeactivatedOperation() {
            assertEquals(SensitiveOperationType.CUSTOMER_DEACTIVATED, customerDeactivateExecutor.supports());

            verifyNoInteractions(objectMapper, customerRepository, userAccountRepository, refreshTokenRepository, invitationRepository, eventPublisher);
        }

    }
    @Nested
    class execute {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve desativar o customer e armazenar o campo 'deactivatedAt' ")
            void shouldDeactivateCustomerAndSetDeactivatedAt() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);

                customerDeactivateExecutor.execute(operation);

                assertEquals(GeneralStatus.INACTIVE, customer.getStatus());
                assertEquals(now, customer.getDeactivatedAt());
                assertNull(customer.getUsersUnlinkedAt());

                verify(objectMapper, times(1)).readValue(operation.getPayload(), CustomerChangeStatusDTO.class);
                verify(customerRepository, times(1)).findByCnpj(customerChangeStatusDTO.cnpj());
                verify(customerTimeService, times(1)).instant();
            }

            @Test
            @DisplayName("deve revogar as sessions de todos os usuários do customer")
            void shouldRevokeSessionsOfAllCustomerUsers() throws JsonProcessingException {
                List<UUID> userIds = List.of(UUID.randomUUID(), UUID.randomUUID());

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findAllUserProfileByCustomerId(customer.getId())).thenReturn(userIds);
                when(refreshTokenRepository.revokeAllActiveByUsers(userIds, TokenRevokedReason.CUSTOMER_DEACTIVATE, now)).thenReturn(userIds.size());

                customerDeactivateExecutor.execute(operation);

                verify(userAccountRepository, times(1)).findAllUserProfileByCustomerId(customer.getId());
                verify(refreshTokenRepository, times(1)).revokeAllActiveByUsers(userIds, TokenRevokedReason.CUSTOMER_DEACTIVATE, now);

            }

            @Test
            @DisplayName("deve revogar todos os convites pendentes do customer")
            void shouldRevokePendingInvitationsOfCustomer() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);
                when(invitationRepository.revokeAllPendingInvitationsByCustomer(customer.getId(), now)).thenReturn(2);

                customerDeactivateExecutor.execute(operation);

                verify(invitationRepository, times(1)).revokeAllPendingInvitationsByCustomer(customer.getId(), now);
            }

            @Test
            @DisplayName("deve publicar o evento de desativação com os users e a data de desvinculo")
            void shouldPublishDeactivatedEventWithUsersAndUnlinkDate() throws JsonProcessingException {
                List<UUID> userIds = List.of(UUID.randomUUID(), UUID.randomUUID());

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findAllUserProfileByCustomerId(customer.getId())).thenReturn(userIds);

                customerDeactivateExecutor.execute(operation);

                ArgumentCaptor<CustomerDeactivatedEvent> eventArgumentCaptor = ArgumentCaptor.forClass(CustomerDeactivatedEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgumentCaptor.capture());
                CustomerDeactivatedEvent eventValue = eventArgumentCaptor.getValue();

                assertEquals(customer.getId(), eventValue.customerId());
                assertEquals(userIds, eventValue.userIds());
                assertEquals(customer.getDeactivatedAt().plus(deactivationGracePeriod), eventValue.unlinkAt());

            }

            @Test
            @DisplayName("deve publicar o evento de fechar as conexões do rabbitmq com os ids de estudantes e motoristas")
            void shouldPublishCloseConnectionsEventWithDriversAndStudents() throws JsonProcessingException {
                List<UUID> studentIds = List.of(UUID.randomUUID(), UUID.randomUUID());
                List<UUID> driverIds = List.of(UUID.randomUUID(), UUID.randomUUID());

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);
                when(studentRepository.findAllByCustomerId(customer.getId())).thenReturn(studentIds);
                when(driverRepository.findAllByCustomerId(customer.getId())).thenReturn(driverIds);

                customerDeactivateExecutor.execute(operation);

                ArgumentCaptor<CloseOpenRabbitMQConnectionsEvent> eventArgumentCaptor = ArgumentCaptor.forClass(CloseOpenRabbitMQConnectionsEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgumentCaptor.capture());
                CloseOpenRabbitMQConnectionsEvent eventValue = eventArgumentCaptor.getValue();

                assertEquals(customer.getId(), eventValue.customerId());
                assertEquals(driverIds, eventValue.driverIds());
                assertEquals(studentIds, eventValue.studentIds());

                verify(studentRepository, times(1)).findAllByCustomerId(customer.getId());
                verify(driverRepository, times(1)).findAllByCustomerId(customer.getId());

            }

            @Test
            @DisplayName("deve buscar o customer pelo cnpj normalizado")
            void shouldLookUpCustomerByNormalizedCnpj() throws JsonProcessingException {
                CustomerChangeStatusDTO dto = new CustomerChangeStatusDTO("12.345.678/0001-95", GeneralStatus.INACTIVE);

                String normalizedCnpj = "12345678000195";

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(dto);
                when(customerRepository.findByCnpj(normalizedCnpj)).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);

                customerDeactivateExecutor.execute(operation);

                verify(customerRepository, times(1)).findByCnpj(normalizedCnpj);
            }

            @Test
            @DisplayName("deve publicar os dois eventos com as listas vazias quando o customer não tiver usuários")
            void shouldPublishEventsWithEmptyListsWhenCustomerHasNoUsers() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);

                when(userAccountRepository.findAllUserProfileByCustomerId(customer.getId())).thenReturn(List.of());
                when(driverRepository.findAllByCustomerId(customer.getId())).thenReturn(List.of());
                when(studentRepository.findAllByCustomerId(customer.getId())).thenReturn(List.of());

                customerDeactivateExecutor.execute(operation);

                // o customer é desativado normalmente
                assertEquals(GeneralStatus.INACTIVE, customer.getStatus());

                verify(eventPublisher, times(1)).publishEvent(new CustomerDeactivatedEvent(customer.getId(), List.of(), now.plus(deactivationGracePeriod)));
                verify(eventPublisher, times(1)).publishEvent(new CloseOpenRabbitMQConnectionsEvent(customer.getId(), List.of(), List.of()));

                verifyNoMoreInteractions(eventPublisher);
            }

            @Test
            @DisplayName("deve iniciar um novo ciclo de desativação quando o customer já tiver sido desativado antes")
            void shouldStartNewCycleWhenCustomerWasDeactivatedBefore() throws JsonProcessingException {
                // histórico do ciclo anterior, mantido após a reativação fora do prazo de 7d
                customer.setDeactivatedAt(now.minus(30, ChronoUnit.DAYS));
                customer.setUsersUnlinkedAt(now.minus(23, ChronoUnit.DAYS));

                List<UUID> userIds = List.of(UUID.randomUUID(), UUID.randomUUID());

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));
                when(customerTimeService.instant()).thenReturn(now);
                when(userAccountRepository.findAllUserProfileByCustomerId(customer.getId())).thenReturn(userIds);

                customerDeactivateExecutor.execute(operation);

                assertEquals(GeneralStatus.INACTIVE, customer.getStatus());

                // as datas do ciclo anterior não podem ser reaproveitadas
                assertEquals(now, customer.getDeactivatedAt());
                assertNull(customer.getUsersUnlinkedAt());

                // o prazo de desvínculo conta a partir da nova desativação
                verify(eventPublisher, times(1)).publishEvent(new CustomerDeactivatedEvent(customer.getId(), userIds, now.plus(deactivationGracePeriod)));
            }
        }
        
        @Nested
        class failureCases {

            @Test
            @DisplayName("deve lançar exception quando o payload da operação for null")
            void shouldThrowPayloadNotFoundExceptionWhenPayloadIsNull() {
                operation.setPayload(null);

                PayloadNotFoundException ex = assertThrows(PayloadNotFoundException.class, () -> customerDeactivateExecutor.execute(operation));

                assertEquals("Payload de desativação do customer não encontrado para a operação sensível: " + operation.getId(), ex.getMessage());

                verifyNoInteractions(objectMapper, customerRepository, userAccountRepository, refreshTokenRepository, invitationRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o payload não for um JSON válido, sem buscar o customer")
            void shouldThrowIllegalArgumentExceptionWhenPayloadIsInvalidJson() throws JsonProcessingException {
                operation.setPayload("payload-invalido");

                JsonProcessingException jsonError = new JsonParseException(null, "JSON inválido");

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenThrow(jsonError);

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> customerDeactivateExecutor.execute(operation));

                assertEquals("Ocorreu um erro durante a desativação do Customer", ex.getMessage());

                // a causa original deve ser preservada
                assertSame(jsonError, ex.getCause());

                verifyNoInteractions(customerRepository, userAccountRepository, refreshTokenRepository, invitationRepository, eventPublisher);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer não existir")
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() throws JsonProcessingException {
                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> customerDeactivateExecutor.execute(operation));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);

                verifyNoInteractions(userAccountRepository, refreshTokenRepository, invitationRepository, eventPublisher);
            }

            @Test
            @DisplayName("cobre o cenário onde o customer já foi desativado entre as etapas de solicitação e aprovação")
            void shouldThrowWhenCustomerIsAlreadyInactive() throws JsonProcessingException {
                Instant previousDeactivation = now.minus(2, ChronoUnit.DAYS);

                customer.setStatus(GeneralStatus.INACTIVE);
                customer.setDeactivatedAt(previousDeactivation);

                when(objectMapper.readValue(operation.getPayload(), CustomerChangeStatusDTO.class)).thenReturn(customerChangeStatusDTO);
                when(customerRepository.findByCnpj(customerChangeStatusDTO.cnpj())).thenReturn(Optional.of(customer));

                CustomerInactiveException ex = assertThrows(CustomerInactiveException.class, () -> customerDeactivateExecutor.execute(operation));

                assertEquals("Não é possível prosseguir, o customer informado já está inativo.", ex.getMessage());

                // o prazo de 7d em andamento não pode ser reiniciado
                assertEquals(previousDeactivation, customer.getDeactivatedAt());

                verifyNoMoreInteractions(objectMapper, customerRepository);

                // nenhuma session ou convite é revogado, e nenhum email é disparado
                verifyNoInteractions(userAccountRepository, refreshTokenRepository, invitationRepository, eventPublisher);
            }
        }
    }
}
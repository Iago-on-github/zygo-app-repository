package com.travel_system.backend_app.service.strategies.customer;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel_system.backend_app.exceptions.*;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.City;
import com.travel_system.backend_app.model.Customer;
import com.travel_system.backend_app.model.SensitiveOperation;
import com.travel_system.backend_app.model.dtos.request.ChangeCustomerPlanPayload;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.CustomerRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.travel_system.backend_app.model.enums.CustomerPlan.PRO;
import static com.travel_system.backend_app.model.enums.CustomerPlan.ULTIMATE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChangeCustomerPlanExecutorTest {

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

        sensitiveOperation = new SensitiveOperation(
                UUID.randomUUID(),
                SensitiveOperationType.CHANGE_CUSTOMER_PLAN,
                "admin@gmail.com",
                "{\"cnpj\":\"11222333000181\",\"newPlan\":\"PRO\"}",
                "fake-verification-token-hash",
                SensitiveOperationStatus.APPROVED,
                Instant.now().plus(10, ChronoUnit.MINUTES),
                Instant.now(),
                null,
                null
        );

        changeCustomerPlanPayload = new ChangeCustomerPlanPayload(customer.getCnpj(), PRO);
    }

    @InjectMocks
    private ChangeCustomerPlanExecutor changeCustomerPlanExecutor;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private ObjectMapper objectMapper;

    private SensitiveOperation sensitiveOperation;
    private Customer customer;

    private ChangeCustomerPlanPayload changeCustomerPlanPayload;

    private ArgumentCaptor<Customer> customerArgCaptor = ArgumentCaptor.forClass(Customer.class);

    @Nested
    @DisplayName("Teste do método de validação de troca de plano para o enum")
    class validateChangePlan {

        @ParameterizedTest
        @CsvSource({"LITE, PRO", "LITE, ULTIMATE", "PRO, ULTIMATE"})
        @DisplayName("deve permitir o update quando o novo plano é válido")
        void shouldAllowUpgrade(CustomerPlan current, CustomerPlan requested) {
            customer.setPlan(current);

            assertDoesNotThrow(() -> customer.getPlan().validateChangeTo(requested));
        }
        
        @Nested
        class failureCases {

            @ParameterizedTest
            @EnumSource(CustomerPlan.class)
            @DisplayName("deve lançar exception quando o plano requisitado for igual ao atual")
            void shouldThrowDuplicateCustomerPlanWhenPlanIsTheSame(CustomerPlan requested) {
                String expectedMsg = "O Customer já possui o plano informado. Para prosseguir, selecione um plano diferente do atual.";
                
                customer.setPlan(requested);

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> customer.getPlan().validateChangeTo(requested));

                assertEquals(expectedMsg, ex.getMessage());
                assertEquals(HttpStatus.CONFLICT, ex.getErrorCode().getHttpStatus());
            }

            @ParameterizedTest
            @ValueSource(strings = {"LITE", "PRO"})
            @DisplayName("Deve lançar exception quando o novo plano for menor do que o atual")
            void shouldThrowPlanDowngradeNotAllowedWhenNewPlanIsLower(CustomerPlan requested) {
                String expectedMsg = "O plano requisitado é menor do que o plano atual.";

                customer.setPlan(ULTIMATE);

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> customer.getPlan().validateChangeTo(requested));

                assertEquals(expectedMsg, ex.getMessage());
                assertEquals(HttpStatus.CONFLICT, ex.getErrorCode().getHttpStatus());
            }

            @ParameterizedTest
            @ValueSource(strings = {"LITE", "PRO"})
            @DisplayName("deve incluir o plano atual e o novo plano no map de details do erro de downgradePlan")
            void shouldIncludeCurrentAndRequestedPlanInDowngradeDetails(CustomerPlan requested) {
                customer.setPlan(ULTIMATE);

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> customer.getPlan().validateChangeTo(requested));

                Map<String, Object> errDetails = ex.getDetails();

                assertEquals(errDetails.get("currentPlan"), customer.getPlan());
                assertEquals(errDetails.get("requestedPlan"), requested);
            }

            @Test
            void shouldThrowWhenRequestedPlanIsNull() {
                String expectedMsg = "O novo plano é obrigatório";

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customer.getPlan().validateChangeTo(null));

                assertEquals(expectedMsg, ex.getMessage());
            }

            @Test
            @DisplayName("deve retornar a lista de planos disponíveis com base no plano atual no map de details")
            void shouldListAllowedPlansInDetails() {
                customer.setPlan(CustomerPlan.LITE);

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> customer.getPlan().validateChangeTo(CustomerPlan.LITE));

                Map<String, Object> errDetails = ex.getDetails();

                assertEquals(errDetails.get("allowedPlans"), List.of(PRO, ULTIMATE));
            }
        }
    }

    @Nested
    class changePlanExecutor {

        @Nested
        class support {

            @Test
            @DisplayName("deve suportar a operação sensível de troca de plano do customer")
            void shouldSupportChangeCustomerPlanOperation() {
                assertEquals(SensitiveOperationType.CHANGE_CUSTOMER_PLAN, changeCustomerPlanExecutor.supports());

                verifyNoInteractions(customerRepository, objectMapper);
            }
        }

        @Nested
        class successCases {

            @Test
            @DisplayName("deve atualizar o plano e salvar com sucesso")
            void shouldUpgradePlanAndSave() throws JsonProcessingException {
                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(changeCustomerPlanPayload);
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);

                changeCustomerPlanExecutor.execute(sensitiveOperation);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                assertEquals(changeCustomerPlanPayload.newPlan(), savedValue.getPlan());

                verify(objectMapper, times(1)).readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class);
                verify(customerRepository, times(1)).findByCnpj(changeCustomerPlanPayload.cnpj());
            }

            @Test
            void shouldLookUpCustomerByNormalizedCnpj() throws JsonProcessingException {
                changeCustomerPlanPayload = new ChangeCustomerPlanPayload("12.345.678/0001-95", ULTIMATE);
                
                String expectedNormalizeCnpj = "12345678000195";

                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(changeCustomerPlanPayload);
                when(customerRepository.findByCnpj(expectedNormalizeCnpj)).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);

                changeCustomerPlanExecutor.execute(sensitiveOperation);
                
                verify(customerRepository, times(1)).findByCnpj(expectedNormalizeCnpj);
            }

            @Test
            @DisplayName("nenhum outro campo do customer, além do de Plano, deve ser alterado")
            void shouldKeepOtherCustomerFieldsUnchanged() throws JsonProcessingException {
                // cópia do estado original, pois o executor altera a mesma instância de customer
                Customer originalCustomer = new Customer(
                        customer.getId(),
                        customer.getName(),
                        customer.getSlug(),
                        customer.getLegalName(),
                        customer.getCnpj(),
                        customer.getContactEmail(),
                        customer.getContactTelephone(),
                        customer.getStatus(),
                        customer.getCity(),
                        customer.getClientSector(),
                        customer.getLogoUrl(),
                        customer.getAddress(),
                        customer.getDeactivatedAt(),
                        customer.getUsersUnlinkedAt(),
                        customer.isHealthDeclarationRequestEnabled(),
                        customer.isRequireResponsibleForMinor(),
                        customer.getRequireResponsibleForMinorSince(),
                        customer.getRegistrationGracePeriodDays(),
                        customer.getRegistrationRenewalWindowDays(),
                        customer.getRegistrationBlockWarningDays(),
                        customer.getPlan(),
                        new HashSet<>(customer.getShifts()),
                        new HashSet<>(customer.getOperatingDays()),
                        customer.getTimeZone(),
                        customer.isTimeZoneConfirmed(),
                        customer.getCreatedAt(),
                        customer.getUpdatedAt()
                );

                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(changeCustomerPlanPayload);
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));
                when(customerRepository.save(customer)).thenReturn(customer);

                changeCustomerPlanExecutor.execute(sensitiveOperation);

                verify(customerRepository, times(1)).save(customerArgCaptor.capture());
                Customer savedValue = customerArgCaptor.getValue();

                // deve ser alterado
                assertEquals(changeCustomerPlanPayload.newPlan(), savedValue.getPlan());

                // todos os outros campos devem continuar iguais
                assertThat(savedValue)
                        .usingRecursiveComparison()
                        .ignoringFields("plan")
                        .isEqualTo(originalCustomer);
            }
        }
    
        @Nested
        class failureCases {

            @Test
            void shouldThrowPayloadNotFoundExceptionWhenPayloadIsNull() {
                sensitiveOperation.setPayload(null);
                
                PayloadNotFoundException ex = assertThrows(PayloadNotFoundException.class, () -> changeCustomerPlanExecutor.execute(sensitiveOperation));
            
                assertEquals("Payload de atualização do plano não encontrado para a operação sensível: " + sensitiveOperation.getId(), ex.getMessage());
                
                verifyNoInteractions(objectMapper, customerRepository);
            }

            @Test
            @DisplayName("deve lançar exception quando o payload não for um JSON válido, sem buscar o customer")
            void shouldThrowIllegalArgumentExceptionWhenPayloadIsInvalidJson() throws JsonProcessingException {
                sensitiveOperation.setPayload("payload-invalido");

                JsonProcessingException jsonError = new JsonParseException(null, "JSON inválido");

                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenThrow(jsonError);

                IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> changeCustomerPlanExecutor.execute(sensitiveOperation));

                assertEquals("Ocorreu um erro durante a mudança de plano para o Customer", ex.getMessage());

                // a causa original deve ser preservada
                assertSame(jsonError, ex.getCause());

                verifyNoInteractions(customerRepository);
            }

            @Test
            void shouldThrowCustomerNotFoundExceptionWhenCustomerDoesNotExist() throws JsonProcessingException {
                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(changeCustomerPlanPayload);
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.empty());

                CustomerNotFoundException ex = assertThrows(CustomerNotFoundException.class, () -> changeCustomerPlanExecutor.execute(sensitiveOperation));

                assertEquals("Customer não encontrado", ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);

            }

            @Test
            @DisplayName("cobre o cenário onde o customer é desativado entre as etapas de solicitação e aprovação")
            void shouldThrowCustomerInactiveExceptionWhenCustomerBecameInactive() throws JsonProcessingException {
                customer.setStatus(GeneralStatus.INACTIVE);

                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(changeCustomerPlanPayload);
                when(customerRepository.findByCnpj(changeCustomerPlanPayload.cnpj())).thenReturn(Optional.of(customer));

                CustomerInactiveException ex = assertThrows(CustomerInactiveException.class, () -> changeCustomerPlanExecutor.execute(sensitiveOperation));

                assertEquals("Não é possível modificar o plano de um customer inativo no sistema", ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);
            }

            @Test
            @DisplayName("cobre o cenário onde o novo plano é igual ao plano atual")
            void shouldThrowDuplicateCustomerPlanWhenPlanIsAlreadyTheSame() throws JsonProcessingException {
                ChangeCustomerPlanPayload dto = new ChangeCustomerPlanPayload(customer.getCnpj(), customer.getPlan());

                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(dto);
                when(customerRepository.findByCnpj(dto.cnpj())).thenReturn(Optional.of(customer));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> changeCustomerPlanExecutor.execute(sensitiveOperation));

                String expectedErrMsg = "O Customer já possui o plano informado. Para prosseguir, selecione um plano diferente do atual.";

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);
            }

            @Test
            @DisplayName("cobre o cenário onde o novo plano é inferior ao plano atual")
            void shouldThrowPlanDowngradeNotAllowedWhenNewPlanIsLower() throws JsonProcessingException {
                customer.setPlan(ULTIMATE);

                ChangeCustomerPlanPayload dto = new ChangeCustomerPlanPayload(customer.getCnpj(), PRO);

                when(objectMapper.readValue(sensitiveOperation.getPayload(), ChangeCustomerPlanPayload.class))
                        .thenReturn(dto);
                when(customerRepository.findByCnpj(dto.cnpj())).thenReturn(Optional.of(customer));

                BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> changeCustomerPlanExecutor.execute(sensitiveOperation));

                String expectedErrMsg = "O plano requisitado é menor do que o plano atual.";

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(objectMapper, customerRepository);
            }
        }
    }
}
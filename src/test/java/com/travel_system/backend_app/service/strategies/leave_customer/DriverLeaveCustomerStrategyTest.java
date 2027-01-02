package com.travel_system.backend_app.service.strategies.leave_customer;

import com.travel_system.backend_app.events.StatusCacheInvalidationEvent;
import com.travel_system.backend_app.exceptions.ResourceInUseException;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Cnh;
import com.travel_system.backend_app.model.Driver;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.request.OwnerBuilt;
import com.travel_system.backend_app.model.enums.*;
import com.travel_system.backend_app.repository.CnhRepository;
import com.travel_system.backend_app.repository.DriverRepository;
import com.travel_system.backend_app.repository.TravelRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import com.travel_system.backend_app.service.HealthDataCleanupService;
import com.travel_system.backend_app.service.RegistrationDataCleanupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverLeaveCustomerStrategyTest {

    @BeforeEach
    void setUp() {
        userAccount = new UserAccount();
        userAccount.setId(UUID.randomUUID());
        userAccount.setEmail("motorista@gmail.com");
        userAccount.setPassword("encoded_password");
        userAccount.setUserAccountType(UserAccountType.DRIVER);
        userAccount.setEmailVerified(true);

        cnh = new Cnh(UUID.randomUUID(), "12345678900", Set.of(CnhCategory.CATEGORY_D), driver, LocalDate.of(2030, 5, 20), LocalDate.of(2005, 5, 20), null, null);

        driver = new Driver();
        driver.setId(UUID.randomUUID());
        driver.assignCustomer(UUID.randomUUID());
        driver.setUserAccount(userAccount);
        driver.setName("João");
        driver.setLastName("Souza");
        driver.setTelephone("11987654321");
        driver.setCpf("12345678901");
        driver.setBirthdate(LocalDate.of(1985, 5, 20));
        driver.setAddress(new Address(UUID.randomUUID(), "Rua das Flores", 100, "Centro", "Campinas", "13010000", "Casa"));
        driver.setProfilePicture("https://example.com/joao.png");
        driver.setDriverShifts(Set.of(Shift.MORNING));
        driver.setAreaOfActivity("Campinas");
        driver.setTotalTrips(10);
        driver.setStatus(GeneralStatus.ACTIVE);
        driver.setCnh(cnh);
    }

    @InjectMocks
    private DriverLeaveCustomerStrategy strategy;

    @Mock
    private DriverRepository driverRepository;
    @Mock
    private TravelRepository travelRepository;
    @Mock
    private CnhRepository cnhRepository;

    @Mock
    private CustomerTimeService customerTimeService;
    @Mock
    private RegistrationDataCleanupService registrationDataCleanupService;
    @Mock
    private HealthDataCleanupService healthDataCleanupService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private static final List<TravelStatus> BLOCKING_STATUSES = List.of(TravelStatus.SCHEDULED, TravelStatus.PENDING, TravelStatus.TRAVELLING);

    private UserAccount userAccount;
    private Driver driver;
    private Cnh cnh;

    @Nested 
    class supports {

        @Test
        void shouldSupportDriver() {
            assertTrue(strategy.supports(UserAccountType.DRIVER));

            verifyNoInteractions(driverRepository, travelRepository, cnhRepository, customerTimeService, registrationDataCleanupService, healthDataCleanupService, eventPublisher);

        }

        @ParameterizedTest
        @EnumSource(value = UserAccountType.class, mode = EXCLUDE, names = "DRIVER")
        void shouldNotSupportOtherAccountTypes(UserAccountType invalidType) {
            assertFalse(strategy.supports(invalidType));

            verifyNoInteractions(driverRepository, travelRepository, cnhRepository, customerTimeService, registrationDataCleanupService, healthDataCleanupService, eventPublisher);

        }
    }

    @Nested
    class validateLeave {

        @Test
        @DisplayName("deve permitir a saida quando o driver entra no bloqueio por viagens")
        void shouldAllowLeaveWhenDriverHasNoBlockingTravels() {
            when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
            when(travelRepository.existsByDriverIdAndTravelStatusIn(driver.getId(), BLOCKING_STATUSES)).thenReturn(false);

            strategy.validateLeave(userAccount);

            verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
            verify(travelRepository, times(1)).existsByDriverIdAndTravelStatusIn(driver.getId(), BLOCKING_STATUSES);
        }

        @Test
        @DisplayName("deve lançar exception quando o driver entrar no bloqueio por viagens")
        void shouldThrowResourceInUseExceptionWhenDriverHasBlockingTravels() {
            when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
            when(travelRepository.existsByDriverIdAndTravelStatusIn(driver.getId(), BLOCKING_STATUSES)).thenReturn(true);

            ResourceInUseException ex = assertThrows(ResourceInUseException.class, () -> strategy.validateLeave(userAccount));

            assertEquals("Não é possível sair do espaço: você possui viagem agendada, pendente ou em andamento.", ex.getMessage());

            verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
            verify(travelRepository, times(1)).existsByDriverIdAndTravelStatusIn(driver.getId(), BLOCKING_STATUSES);
        }

        @Test
        void shouldCheckAllBlockingStatuses() {
            when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));

            strategy.validateLeave(userAccount);

            ArgumentCaptor<List<TravelStatus>> statusCaptor = ArgumentCaptor.captor();
            verify(travelRepository, times(1)).existsByDriverIdAndTravelStatusIn(eq(driver.getId()), statusCaptor.capture());

            List<TravelStatus> checkedStatuses = statusCaptor.getValue();

            // compara como Set porque a ordem dos status não importa para a consulta
            assertEquals(3, checkedStatuses.size());
            assertEquals(Set.of(TravelStatus.SCHEDULED, TravelStatus.PENDING, TravelStatus.TRAVELLING), Set.copyOf(checkedStatuses));
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenDriverNotFound() {
            when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> strategy.validateLeave(userAccount));

            assertEquals("Motorista não encontrado pelo email: " + userAccount.getEmail(), ex.getMessage());

            verifyNoInteractions(travelRepository);
        }
    }

    @Nested
    class unlinkFromCustomer {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve desvincular o motorista da sua conta")
            void shouldUnlinkDriverFromAccount() {
                Instant now = Instant.now();

                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
                when(customerTimeService.instant()).thenReturn(now);

                strategy.unlinkFromCustomer(userAccount);

                assertNull(driver.getUserAccount());
                assertEquals(GeneralStatus.INACTIVE, driver.getStatus());
                assertEquals(now, driver.getLeftAt());

                verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
                verify(customerTimeService, times(1)).instant();
            }

            @Test
            @DisplayName("deve limpar os dados pessoais do motorista")
            void shouldClearPersonalData() {
                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
                doAnswer(inv -> {
                    Cnh cnh = inv.getArgument(0);
                    System.out.println("cnh deletada: " + cnh.getId());
                    return null;
                }).when(cnhRepository).delete(any(Cnh.class));

                strategy.unlinkFromCustomer(userAccount);

                assertAll("limpar os dados pessoais",
                        () -> assertNull(driver.getTelephone()),
                        () -> assertNull(driver.getCpf()),
                        () -> assertNull(driver.getBirthdate()),
                        () -> assertNull(driver.getAddress()),
                        () -> assertNull(driver.getCnh())
                );

                verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
                
            }

            @Test
            @DisplayName("os dados para histórico, como nome, foto e sobrenome continuam iguais")
            void shouldKeepHistoricalData() {
                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));

                strategy.unlinkFromCustomer(userAccount);

                assertAll("manter os dados de histórico",
                        () -> assertNotNull(driver.getName()),
                        () -> assertNotNull(driver.getLastName()),
                        () -> assertNotNull(driver.getProfilePicture())
                        );

                verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
            }

            @Test
            @DisplayName("deve deletar a CNH quando o driver tiver uma")
            void shouldDeleteCnhWhenDriverHasOne() {
                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
                doAnswer(inv -> {
                    Cnh cnh = inv.getArgument(0);
                    System.out.println("cnh deletada: " + cnh.getId());
                    return null;
                }).when(cnhRepository).delete(cnh);

                strategy.unlinkFromCustomer(userAccount);

                assertNull(driver.getCnh());

                verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
                verify(cnhRepository, times(1)).delete(cnh);
            }

            @Test
            @DisplayName("não deve deletar a cnh quando o motorista nao tiver uma")
            void shouldNotDeleteCnhWhenDriverHasNone() {
                driver.setCnh(null);

                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));

                strategy.unlinkFromCustomer(userAccount);

                assertNull(driver.getCnh());

                verifyNoInteractions(cnhRepository);
            }

            @Test
            @DisplayName("deve limpar os registros de saúde e de matrícula")
            void shouldCleanUpHealthAndRegistrationData() {
                OwnerBuilt ownerBuilt = new OwnerBuilt(OwnerType.DRIVER, driver.getId());

                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
                doNothing().when(healthDataCleanupService).deleteAllByOwner(ownerBuilt);
                doNothing().when(registrationDataCleanupService).deleteAllByOwner(ownerBuilt);

                strategy.unlinkFromCustomer(userAccount);

                verify(healthDataCleanupService, times(1)).deleteAllByOwner(ownerBuilt);
                verify(registrationDataCleanupService, times(1)).deleteAllByOwner(ownerBuilt);

            }

            @Test
            @DisplayName("deve publicar o evento de invalidação de cache do status da matrícula")
            void shouldPublishStatusCacheInvalidationEvent() {
                OwnerBuilt ownerBuilt = new OwnerBuilt(OwnerType.DRIVER, driver.getId());

                when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));

                strategy.unlinkFromCustomer(userAccount);

                ArgumentCaptor<StatusCacheInvalidationEvent> eventArgCaptor = ArgumentCaptor.forClass(StatusCacheInvalidationEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());

                assertEquals(driver.getCustomerId(), eventArgCaptor.getValue().customerId());
                assertEquals(ownerBuilt, eventArgCaptor.getValue().ownerBuilt());
            }
        }

        @Test
        @DisplayName("deve lançar exception e não alterar nada quando o motorista não for encontrado")
        void shouldThrowAccessDeniedExceptionWhenDriverNotFound() {
            when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> strategy.unlinkFromCustomer(userAccount));

            assertEquals("Motorista não encontrado pelo email: " + userAccount.getEmail(), ex.getMessage());

            verify(driverRepository, times(1)).findByEmail(userAccount.getEmail());
            verifyNoInteractions(cnhRepository, customerTimeService, registrationDataCleanupService, healthDataCleanupService, eventPublisher);
        }

        @Test
        @DisplayName("deve propagar a exception e não desvincular o motorista quando a limpeza dos dados falhar")
        void shouldPropagateExceptionWhenDataCleanupFails() {
            OwnerBuilt ownerBuilt = new OwnerBuilt(OwnerType.DRIVER, driver.getId());
            RuntimeException cleanupException = new RuntimeException("falha ao limpar os dados de saúde");

            when(driverRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(driver));
            doThrow(cleanupException).when(healthDataCleanupService).deleteAllByOwner(ownerBuilt);

            RuntimeException ex = assertThrows(RuntimeException.class, () -> strategy.unlinkFromCustomer(userAccount));

            assertSame(cleanupException, ex);

            // o motorista continua vinculado e com os dados intactos
            assertEquals(userAccount, driver.getUserAccount());
            assertEquals(GeneralStatus.ACTIVE, driver.getStatus());
            assertNull(driver.getLeftAt());
            assertEquals(cnh, driver.getCnh());

            verify(healthDataCleanupService, times(1)).deleteAllByOwner(ownerBuilt);
            verifyNoInteractions(registrationDataCleanupService, cnhRepository, customerTimeService, eventPublisher);
        }
    }
}

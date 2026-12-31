package com.travel_system.backend_app.service.strategies.leave_customer;

import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.model.Address;
import com.travel_system.backend_app.model.Administrator;
import com.travel_system.backend_app.model.Invitation;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.GeneralStatus;
import com.travel_system.backend_app.model.enums.InvitationStatus;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.AdministratorRepository;
import com.travel_system.backend_app.repository.InvitationRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdministratorLeaveCustomerStrategyTest {

    @BeforeEach
    void setUp() {
        now = Instant.parse("2026-01-15T12:00:00Z");

        userAccount = new UserAccount();
        userAccount.setId(UUID.randomUUID());
        userAccount.setEmail("admin@gmail.com");
        userAccount.setPassword("encoded_password");
        userAccount.setUserAccountType(UserAccountType.ADMINISTRATOR);
        userAccount.setEmailVerified(true);

        administrator = new Administrator();
        administrator.setId(UUID.randomUUID());
        administrator.setUserAccount(userAccount);
        administrator.setName("Carlos");
        administrator.setLastName("Silva");
        administrator.setTelephone("11987654321");
        administrator.setAddress(new Address(UUID.randomUUID(), "Rua das Flores", 100, "Centro", "Campinas", "13010000", "Casa"));
        administrator.setProfilePicture("https://example.com/carlos.png");
        administrator.setCpf("12345678901");
        administrator.setBirthdate(LocalDate.of(1985, 5, 20));
        administrator.setJobTitle("Coordenador");
        administrator.setStatus(GeneralStatus.ACTIVE);

        invitation = new Invitation();
        invitation.setId(UUID.randomUUID());
        invitation.setInvitedUserAccountId(UUID.randomUUID());
        invitation.setInvitedIdentifier("convidado@gmail.com");
        invitation.setTargetUserType(TargetUserType.STUDENT);
        invitation.setInvitationStatus(InvitationStatus.PENDING);
        invitation.setVerificationTokenHash("token-hash");
        invitation.setInvitedBy(userAccount.getId());
        invitation.setCreatedAt(now.minus(1, ChronoUnit.DAYS));
        invitation.setExpiresAt(now.plus(6, ChronoUnit.DAYS));
    }

    @InjectMocks
    private AdministratorLeaveCustomerStrategy strategy;

    @Mock
    private AdministratorRepository administratorRepository;
    @Mock
    private InvitationRepository invitationRepository;

    @Mock
    private CustomerTimeService customerTimeService;

    private UserAccount userAccount;
    private Administrator administrator;
    private Invitation invitation;
    private Instant now;
    
    @Nested
    class supports {

        @Test
        void shouldSupportAdministrator() {
            assertTrue(strategy.supports(UserAccountType.ADMINISTRATOR));

            verifyNoInteractions(administratorRepository,customerTimeService, invitationRepository );
        }

        @ParameterizedTest
        @EnumSource(value = UserAccountType.class, names = "ADMINISTRATOR", mode = EXCLUDE)
        void shouldNotSupportOtherAccountTypes(UserAccountType type) {
            assertFalse(strategy.supports(type));

            verifyNoInteractions(administratorRepository,customerTimeService, invitationRepository );

        }
    }

    @Nested
    class validateLeave {

        @Test
        void shouldAllowLeaveWhenThereAreOtherActiveAdministrators() {
            when(administratorRepository.countActiveAdministrators(GeneralStatus.ACTIVE)).thenReturn(2);

            strategy.validateLeave(userAccount);

            verify(administratorRepository, times(1)).countActiveAdministrators(GeneralStatus.ACTIVE);
        }

        @Test
        void shouldThrowDomainValidationExceptionWhenOnlyOneActiveAdministratorRemains() {
            when(administratorRepository.countActiveAdministrators(GeneralStatus.ACTIVE)).thenReturn(1);

            DomainValidationException ex = assertThrows(DomainValidationException.class, () -> strategy.validateLeave(userAccount));

            assertEquals("Você é o único Administrador ativo no espaço, não é possível prosseguir", ex.getMessage());
        }

        @Test
        void shouldThrowDomainValidationExceptionWhenThereAreNoActiveAdministrators() {
            when(administratorRepository.countActiveAdministrators(GeneralStatus.ACTIVE)).thenReturn(0);

            DomainValidationException ex = assertThrows(DomainValidationException.class, () -> strategy.validateLeave(userAccount));

            assertEquals("Você é o único Administrador ativo no espaço, não é possível prosseguir", ex.getMessage());
        }
    }

    @Nested
    class unlinkFromCustomer {

        @Test
        @DisplayName("deve desvincular o administrador a sua conta")
        void shouldUnlinkAdministratorFromAccount() {
            when(administratorRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(administrator));
            when(customerTimeService.instant()).thenReturn(now);

            strategy.unlinkFromCustomer(userAccount);

            assertNull(administrator.getUserAccount());
            assertEquals(GeneralStatus.INACTIVE, administrator.getStatus());
            assertEquals(now, administrator.getLeftAt());
        }

        @Test
        void shouldClearPersonalData() {
            when(administratorRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(administrator));
            when(customerTimeService.instant()).thenReturn(now);

            strategy.unlinkFromCustomer(userAccount);

            assertNull(administrator.getTelephone());
            assertNull(administrator.getCpf());
            assertNull(administrator.getBirthdate());
            assertNull(administrator.getAddress());
        }

        @Test
        @DisplayName("deve manter inalterados os dados de históricos")
        void shouldKeepHistoricalData() {
            when(administratorRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(administrator));
            when(customerTimeService.instant()).thenReturn(now);

            strategy.unlinkFromCustomer(userAccount);

            assertEquals("Carlos", administrator.getName());
            assertEquals("Silva", administrator.getLastName());
            assertEquals("Coordenador", administrator.getJobTitle());
            assertEquals("https://example.com/carlos.png", administrator.getProfilePicture());
        }

        @Test
        void shouldRevokePendingInvitationsSentByAdministrator() {
            when(administratorRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(administrator));
            when(customerTimeService.instant()).thenReturn(now);
            when(invitationRepository.findAllByInvitedByAndInvitationStatus(userAccount.getId(), InvitationStatus.PENDING)).thenReturn(List.of(invitation));

            strategy.unlinkFromCustomer(userAccount);

            assertEquals(InvitationStatus.REVOKED, invitation.getInvitationStatus());
            assertEquals(now, invitation.getRespondedAt());
        }

        @Test
        void shouldUnlinkWhenAdministratorHasNoPendingInvitations() {
            when(administratorRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.of(administrator));
            when(customerTimeService.instant()).thenReturn(now);
            when(invitationRepository.findAllByInvitedByAndInvitationStatus(userAccount.getId(), InvitationStatus.PENDING)).thenReturn(List.of());

            strategy.unlinkFromCustomer(userAccount);

            assertNull(administrator.getUserAccount());
            assertEquals(GeneralStatus.INACTIVE, administrator.getStatus());
            assertEquals(now, administrator.getLeftAt());

            verify(invitationRepository, times(1)).findAllByInvitedByAndInvitationStatus(userAccount.getId(), InvitationStatus.PENDING);
        }

        @Test
        void shouldThrowAccessDeniedExceptionWhenAdministratorIsNotFound() {
            when(administratorRepository.findByEmail(userAccount.getEmail())).thenReturn(Optional.empty());

            AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> strategy.unlinkFromCustomer(userAccount));

            assertEquals("Administrator não encontrado pelo email: " + userAccount.getEmail(), ex.getMessage());

            verifyNoInteractions(invitationRepository, customerTimeService);
        }
    }
}
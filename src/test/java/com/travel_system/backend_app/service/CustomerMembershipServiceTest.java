package com.travel_system.backend_app.service;

import com.travel_system.backend_app.events.ClearRestrictionCacheEvent;
import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.exceptions.PermissionNotFoundException;
import com.travel_system.backend_app.interfaces.LeaveCustomerStrategy;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.AuthTokens;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import com.travel_system.backend_app.service.strategies.leave_customer.AdministratorLeaveCustomerStrategy;
import com.travel_system.backend_app.service.strategies.leave_customer.DriverLeaveCustomerStrategy;
import com.travel_system.backend_app.service.strategies.leave_customer.ResponsibleAdultLeaveCustomerStrategy;
import com.travel_system.backend_app.service.strategies.leave_customer.StudentLeaveCustomerStrategy;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerMembershipServiceTest {

    @BeforeEach
    void setUp() {
        userAccount = new UserAccount();
        userAccount.setId(UUID.randomUUID());
        userAccount.setEmail("motorista@gmail.com");
        userAccount.setPassword("encoded_password");
        userAccount.setUserAccountType(UserAccountType.DRIVER);
        userAccount.setEmailVerified(true);
        userAccount.getPermissions().add(new Permissions(UserAccountType.DRIVER.getRole()));

        Instant issuedAt = Instant.now();
        Instant refreshExpiresAt = issuedAt.plus(2, ChronoUnit.HOURS);

        refreshSession = new RefreshTokenService.RefreshSession(UUID.randomUUID(), UUID.randomUUID(), refreshExpiresAt);
        issuedTokens = new IssuedTokens("fake-access-token", issuedAt.plus(15, ChronoUnit.MINUTES), "fake-refresh-token", refreshExpiresAt, issuedAt);

        customerMembershipService = new CustomerMembershipService(
                List.of(studentLeaveCustomerStrategy, driverLeaveCustomerStrategy),
                userAccountRepository, permissionsService, refreshTokenService,
                jwtTokenProvider, setupAuthenticationService, eventPublisher
        );
    }

    private CustomerMembershipService customerMembershipService;

    @Mock
    private StudentLeaveCustomerStrategy studentLeaveCustomerStrategy;
    @Mock
    private DriverLeaveCustomerStrategy driverLeaveCustomerStrategy;

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private PermissionsService permissionsService;
    @Mock
    private RefreshTokenService refreshTokenService;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private SetupAuthenticationService setupAuthenticationService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private UserAccount userAccount;

    RefreshTokenService.RefreshSession refreshSession;
    IssuedTokens issuedTokens;

    @Nested
    class leaveCustomer {

        @Nested
        class successCases {

            @Test
            @DisplayName("deve usar apenas a estratégia que suportar o tipo de conta correspondente")
            void shouldUseOnlyStrategyThatSupportsAccountType() {
                Permissions unassignedPerm = new Permissions(UserAccountType.UNASSIGNED.getRole());

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(userAccount.getUserAccountType())).thenReturn(true);
                doAnswer(inv -> {
                    UserAccount user = inv.getArgument(0);
                    user.getPermissions().clear();
                    user.getPermissions().add(unassignedPerm);
                    return null;
                }).when(permissionsService).assignPermissions(any(), eq(UserAccountType.UNASSIGNED));
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(eq(userAccount.getId()), eq(List.of(unassignedPerm.getDescription())), isNull(), eq(refreshSession)))
                        .thenReturn(issuedTokens);

                AuthTokens result = customerMembershipService.leaveCustomer(userAccount.getEmail());

                assertNotNull(result);

                assertEquals(result.accessToken(), issuedTokens.accessToken());
                assertEquals(result.refreshToken(), issuedTokens.refreshToken());

                verify(userAccountRepository, times(1)).findByEmailForUpdate(userAccount.getEmail());
                verify(driverLeaveCustomerStrategy, times(2)).supports(UserAccountType.DRIVER);
                verify(driverLeaveCustomerStrategy, times(1)).validateLeave(userAccount);
                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(userAccount.getEmail(), SensitiveOperationType.LEAVE_CUSTOMER);
                verify(driverLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);
                verify(permissionsService, times(1)).assignPermissions(userAccount, UserAccountType.UNASSIGNED);
                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                verify(jwtTokenProvider, times(1)).issueTokens(eq(userAccount.getId()), eq(List.of(unassignedPerm.getDescription())), isNull(), eq(refreshSession));

                verify(studentLeaveCustomerStrategy, times(2)).supports(UserAccountType.DRIVER);
                verifyNoMoreInteractions(studentLeaveCustomerStrategy);

                assertEquals(UserAccountType.UNASSIGNED, userAccount.getUserAccountType());
            }

            @Test
            @DisplayName("deve executar os passos do service na ordem esperada")
            void shouldExecuteStepsInExpectedOrder() {
                Permissions unassignedPerm = new Permissions(UserAccountType.UNASSIGNED.getRole());

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(userAccount.getUserAccountType())).thenReturn(true);
                doAnswer(inv -> {
                    UserAccount user = inv.getArgument(0);
                    user.getPermissions().clear();
                    user.getPermissions().add(unassignedPerm);
                    return null;
                }).when(permissionsService).assignPermissions(any(), eq(UserAccountType.UNASSIGNED));
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(eq(userAccount.getId()), eq(List.of(unassignedPerm.getDescription())), isNull(), eq(refreshSession)))
                        .thenReturn(issuedTokens);

                customerMembershipService.leaveCustomer(userAccount.getEmail());

                InOrder inOrder = inOrder(driverLeaveCustomerStrategy, setupAuthenticationService, permissionsService, refreshTokenService, jwtTokenProvider);
                inOrder.verify(driverLeaveCustomerStrategy).validateLeave(userAccount);
                inOrder.verify(setupAuthenticationService).consumeSensitiveOperationPermission(userAccount.getEmail(), SensitiveOperationType.LEAVE_CUSTOMER);
                inOrder.verify(driverLeaveCustomerStrategy).unlinkFromCustomer(userAccount);
                inOrder.verify(permissionsService).assignPermissions(userAccount, UserAccountType.UNASSIGNED);
                inOrder.verify(refreshTokenService).startSession(userAccount.getId());
                inOrder.verify(jwtTokenProvider).issueTokens(eq(userAccount.getId()), eq(List.of(unassignedPerm.getDescription())), isNull(), eq(refreshSession));
            }

            @Test
            @DisplayName("deve chaamr o service de operação sensível com os dados corretos")
            void shouldConsumeLeaveCustomerSensitivePermission() {
                Permissions unassignedPerm = new Permissions(UserAccountType.UNASSIGNED.getRole());

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(userAccount.getUserAccountType())).thenReturn(true);
                doAnswer(inv -> {
                    UserAccount user = inv.getArgument(0);
                    user.getPermissions().clear();
                    user.getPermissions().add(unassignedPerm);
                    return null;
                }).when(permissionsService).assignPermissions(any(), eq(UserAccountType.UNASSIGNED));
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(eq(userAccount.getId()), eq(List.of(unassignedPerm.getDescription())), isNull(), eq(refreshSession)))
                        .thenReturn(issuedTokens);

                customerMembershipService.leaveCustomer(userAccount.getEmail());

                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(userAccount.getEmail(), SensitiveOperationType.LEAVE_CUSTOMER);
            }

            @Test
            @DisplayName("deve fazer o tipo da conta ser UNASSIGNED")
            void shouldResetAccountToUnassigned() {
                Permissions unassignedPerm = new Permissions(UserAccountType.UNASSIGNED.getRole());

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(userAccount.getUserAccountType())).thenReturn(true);
                doAnswer(inv -> {
                    UserAccount user = inv.getArgument(0);
                    user.getPermissions().clear();
                    user.getPermissions().add(unassignedPerm);
                    return null;
                }).when(permissionsService).assignPermissions(any(), eq(UserAccountType.UNASSIGNED));
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(eq(userAccount.getId()), eq(List.of(unassignedPerm.getDescription())), isNull(), eq(refreshSession)))
                        .thenReturn(issuedTokens);

                customerMembershipService.leaveCustomer(userAccount.getEmail());

                assertEquals(UserAccountType.UNASSIGNED, userAccount.getUserAccountType());

                verify(permissionsService, times(1)).assignPermissions(userAccount, UserAccountType.UNASSIGNED);
            }

            @Test
            @DisplayName("deve emitir os tokens com as permissões atualizadas, sem a role antiga e sem customer")
            void shouldIssueTokensFromUpdatedPermissions() {
                Permissions unassignedPerm = new Permissions(UserAccountType.UNASSIGNED.getRole());

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(userAccount.getUserAccountType())).thenReturn(true);
                doAnswer(inv -> {
                    UserAccount user = inv.getArgument(0);
                    user.getPermissions().clear();
                    user.getPermissions().add(unassignedPerm);
                    return null;
                }).when(permissionsService).assignPermissions(any(), eq(UserAccountType.UNASSIGNED));
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), anyList(), any(), any())).thenReturn(issuedTokens);

                AuthTokens result = customerMembershipService.leaveCustomer(userAccount.getEmail());

                ArgumentCaptor<List<String>> rolesCaptor = ArgumentCaptor.captor();
                verify(jwtTokenProvider, times(1)).issueTokens(eq(userAccount.getId()), rolesCaptor.capture(), isNull(), eq(refreshSession));

                assertEquals(List.of(UserAccountType.UNASSIGNED.getRole()), rolesCaptor.getValue());
                assertEquals(issuedTokens.accessToken(), result.accessToken());
                assertEquals(issuedTokens.refreshToken(), result.refreshToken());
            }

            @Test
            @DisplayName("deve emitir os tokens sem customer e vinculados à nova sessão")
            void shouldIssueTokensWithoutCustomerInNewSession() {
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), anyList(), any(), any())).thenReturn(issuedTokens);

                customerMembershipService.leaveCustomer(userAccount.getEmail());

                ArgumentCaptor<UUID> customerIdCaptor = ArgumentCaptor.captor();
                ArgumentCaptor<RefreshTokenService.RefreshSession> sessionCaptor = ArgumentCaptor.captor();

                verify(refreshTokenService, times(1)).startSession(userAccount.getId());
                verify(jwtTokenProvider, times(1)).issueTokens(eq(userAccount.getId()), anyList(), customerIdCaptor.capture(), sessionCaptor.capture());

                assertNull(customerIdCaptor.getValue());
                assertSame(refreshSession, sessionCaptor.getValue());
            }

            @Test
            @DisplayName("deve retornar o access token e o refresh token emitidos")
            void shouldReturnTokensFromIssuedTokens() {
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), anyList(), any(), any())).thenReturn(issuedTokens);

                AuthTokens result = customerMembershipService.leaveCustomer(userAccount.getEmail());

                assertNotNull(result);
                assertEquals(issuedTokens.accessToken(), result.accessToken());
                assertEquals(issuedTokens.refreshToken(), result.refreshToken());
            }

            @Test
            @DisplayName("deve usar a primeira estratégia da lista quando mais de uma suportar o tipo de conta")
            void shouldUseFirstSupportingStrategyWhenMoreThanOneMatches() {
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(studentLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                // lenient - a busca para na primeira estratégia, então esse stub não chega a ser usado
                lenient().when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                when(refreshTokenService.startSession(userAccount.getId())).thenReturn(refreshSession);
                when(jwtTokenProvider.issueTokens(any(), anyList(), any(), any())).thenReturn(issuedTokens);

                customerMembershipService.leaveCustomer(userAccount.getEmail());

                verify(studentLeaveCustomerStrategy, times(1)).validateLeave(userAccount);
                verify(studentLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);

                verify(driverLeaveCustomerStrategy, never()).validateLeave(any());
                verify(driverLeaveCustomerStrategy, never()).unlinkFromCustomer(any());
            }
        }
        
        @Nested
        class failureCases {

            @Test
            void shouldThrowAccessDeniedExceptionWhenUserAccountNotFound() {
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.empty());

                AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> customerMembershipService.leaveCustomer(userAccount.getEmail()));

                assertEquals("Usuário não autenticado", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository);

                verifyNoInteractions(driverLeaveCustomerStrategy, setupAuthenticationService, permissionsService, refreshTokenService, jwtTokenProvider);
            
            }

            @ParameterizedTest
            @EnumSource(value = UserAccountType.class, names = {"UNASSIGNED", "PLATFORM_ADMINISTRATOR"})
            @DisplayName("deve lançar exception quando o tipo de conta não é suportado por nenhuma strategy")
            void shouldThrowDomainValidationExceptionWhenNoStrategySupportsAccountType(UserAccountType invalidUserAccoutType) {
                userAccount.setUserAccountType(invalidUserAccoutType);
                
                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(invalidUserAccoutType)).thenReturn(false);

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerMembershipService.leaveCustomer(userAccount.getEmail()));

                assertEquals("Operação indisponível para este tipo de conta", ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, driverLeaveCustomerStrategy);

                verifyNoInteractions(setupAuthenticationService, permissionsService, refreshTokenService, jwtTokenProvider);

            }

            @Test
            void shouldPropagateExceptionWhenLeaveValidationFails() {
                RuntimeException rte = new RuntimeException("Erro ao remover o usuário do customer");

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(rte).when(driverLeaveCustomerStrategy).validateLeave(userAccount);

                RuntimeException ex = assertThrows(RuntimeException.class, () -> customerMembershipService.leaveCustomer(userAccount.getEmail()));

                assertEquals(rte.getMessage(), ex.getMessage());

                verifyNoMoreInteractions(userAccountRepository, driverLeaveCustomerStrategy);

                verifyNoInteractions(setupAuthenticationService, permissionsService, refreshTokenService, jwtTokenProvider);

            }

            @Test
            void shouldPropagateExceptionWhenSensitivePermissionIsMissingOrExpired() {
                RuntimeException rte = new RuntimeException("Erro ao conferir a identidade do usuário logado");

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(rte).when(setupAuthenticationService).consumeSensitiveOperationPermission(userAccount.getEmail(), SensitiveOperationType.LEAVE_CUSTOMER);

                RuntimeException ex = assertThrows(RuntimeException.class, () -> customerMembershipService.leaveCustomer(userAccount.getEmail()));

                assertEquals(rte.getMessage(), ex.getMessage());

                verify(driverLeaveCustomerStrategy, times(1)).validateLeave(userAccount);
                verify(driverLeaveCustomerStrategy, never()).unlinkFromCustomer(any());

                verifyNoInteractions(permissionsService, refreshTokenService, jwtTokenProvider);
            }

            @Test
            @DisplayName("deve propagar a exception quando a desvinculação falhar, sem trocar permissões nem emitir tokens")
            void shouldPropagateExceptionWhenUnlinkFails() {
                RuntimeException rte = new RuntimeException("Erro ao desvincular o usuário do customer");

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(rte).when(driverLeaveCustomerStrategy).unlinkFromCustomer(userAccount);

                RuntimeException ex = assertThrows(RuntimeException.class, () -> customerMembershipService.leaveCustomer(userAccount.getEmail()));

                assertSame(rte, ex);
                assertEquals(UserAccountType.DRIVER, userAccount.getUserAccountType());

                verify(driverLeaveCustomerStrategy, times(1)).validateLeave(userAccount);
                verify(setupAuthenticationService, times(1)).consumeSensitiveOperationPermission(userAccount.getEmail(), SensitiveOperationType.LEAVE_CUSTOMER);

                verifyNoInteractions(permissionsService, refreshTokenService, jwtTokenProvider);
            }

            @Test
            @DisplayName("deve propagar a exception quando a troca de permissões falhar, sem emitir tokens")
            void shouldPropagateExceptionWhenPermissionAssignmentFails() {
                PermissionNotFoundException pnf = new PermissionNotFoundException("Permissão não encontrada");

                when(userAccountRepository.findByEmailForUpdate(userAccount.getEmail())).thenReturn(Optional.of(userAccount));
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(pnf).when(permissionsService).assignPermissions(userAccount, UserAccountType.UNASSIGNED);

                PermissionNotFoundException ex = assertThrows(PermissionNotFoundException.class, () -> customerMembershipService.leaveCustomer(userAccount.getEmail()));

                assertSame(pnf, ex);
                assertEquals(UserAccountType.DRIVER, userAccount.getUserAccountType());

                verify(driverLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);

                verifyNoInteractions(refreshTokenService, jwtTokenProvider);
            }
        }
    }

    @Nested
    class resetToUnassigned {
        
        @Nested
        class successCases {

            @Test
            @DisplayName("deve desvincular usando a estratégia que suporta o atual tipo da conta")
            void shouldUnlinkUsingStrategyThatSupportsCurrentAccountType() {
                TokenRevokedReason revokedReason = TokenRevokedReason.CUSTOMER_LEAVE;

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);

                customerMembershipService.resetToUnassigned(userAccount, revokedReason);

                assertEquals(UserAccountType.UNASSIGNED, userAccount.getUserAccountType());

                verify(driverLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);
                verify(studentLeaveCustomerStrategy, never()).unlinkFromCustomer(any());
                verify(permissionsService, times(1)).assignPermissions(userAccount, UserAccountType.UNASSIGNED);
                verify(refreshTokenService, times(1)).revokeAllForUser(userAccount.getId(), revokedReason);
            }

            @Test
            @DisplayName("deve resolver a strategy e desvincular antes de mudar o tipo da conta")
            void shouldResolveStrategyBeforeChangingAccountType() {
                TokenRevokedReason revokedReason = TokenRevokedReason.CUSTOMER_LEAVE;

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doAnswer(inv -> {
                    UserAccount account = inv.getArgument(0);
                    // no momento da desvinculação, a conta ainda deve ter o tipo original
                    assertEquals(UserAccountType.DRIVER, account.getUserAccountType());
                    return null;
                }).when(driverLeaveCustomerStrategy).unlinkFromCustomer(userAccount);

                customerMembershipService.resetToUnassigned(userAccount, revokedReason);

                verify(driverLeaveCustomerStrategy, times(1)).supports(UserAccountType.DRIVER);
                verify(driverLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);
            }

            @Test
            void shouldAssignUnassignedPermissions() {
                TokenRevokedReason revokedReason = TokenRevokedReason.CUSTOMER_LEAVE;

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doNothing().when(permissionsService).assignPermissions(userAccount, UserAccountType.UNASSIGNED);

                customerMembershipService.resetToUnassigned(userAccount, revokedReason);

                verify(permissionsService, times(1)).assignPermissions(userAccount, UserAccountType.UNASSIGNED);
            }

            @Test
            void shouldChangeAccountTypeToUnassigned() {
                TokenRevokedReason revokedReason = TokenRevokedReason.CUSTOMER_LEAVE;

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);

                customerMembershipService.resetToUnassigned(userAccount, revokedReason);

                assertEquals(UserAccountType.UNASSIGNED, userAccount.getUserAccountType());
            }

            @ParameterizedTest
            @EnumSource(value = TokenRevokedReason.class, names = {"CUSTOMER_LEAVE", "CUSTOMER_DEACTIVATE"})
            @DisplayName("garante que o valor recebido é repassado e não um fixo")
            void shouldRevokeAllSessionsWithGivenReason(TokenRevokedReason revokedReason) {
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doNothing().when(refreshTokenService).revokeAllForUser(userAccount.getId(), revokedReason);

                customerMembershipService.resetToUnassigned(userAccount, revokedReason);

                verify(refreshTokenService, times(1)).revokeAllForUser(userAccount.getId(), revokedReason);
            }

            @Test
            void shouldPublishClearRestrictionCacheEvent() {
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);

                customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_DEACTIVATE);

                ArgumentCaptor<ClearRestrictionCacheEvent> eventArgCaptor = ArgumentCaptor.forClass(ClearRestrictionCacheEvent.class);

                verify(eventPublisher, times(1)).publishEvent(eventArgCaptor.capture());
                ClearRestrictionCacheEvent eventValue = eventArgCaptor.getValue();

                assertEquals(userAccount.getId(), eventValue.userAccountId());
            }

            @Test
            @DisplayName("deve executar os componentes na ordem esperada")
            void shouldExecuteStepsInExpectedOrder() {
                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);

                customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_DEACTIVATE);

                InOrder inOrder = inOrder(driverLeaveCustomerStrategy, permissionsService, refreshTokenService, eventPublisher);

                inOrder.verify(driverLeaveCustomerStrategy).unlinkFromCustomer(userAccount);
                inOrder.verify(permissionsService).assignPermissions(userAccount, UserAccountType.UNASSIGNED);
                inOrder.verify(refreshTokenService).revokeAllForUser(userAccount.getId(), TokenRevokedReason.CUSTOMER_DEACTIVATE);
                inOrder.verify(eventPublisher).publishEvent(any(ClearRestrictionCacheEvent.class));
                inOrder.verifyNoMoreInteractions();

            }

            @Test
            void shouldUseFirstSupportingStrategyWhenMoreThanOneMatches() {
                // a strategy de student é a primeira da lista montada no setUp
                when(studentLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                // lenient porque a busca para na primeira compatível e este stub não chega a ser usado
                lenient().when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);

                customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_LEAVE);

                verify(studentLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);
                verify(driverLeaveCustomerStrategy, never()).unlinkFromCustomer(any());
            }
        }

        @Nested
        class failureCases {

            @ParameterizedTest
            @EnumSource(value = UserAccountType.class, names = {"UNASSIGNED", "PLATFORM_ADMINISTRATOR"})
            void shouldThrowDomainValidationExceptionWhenNoStrategySupportsAccountType(UserAccountType invalidType) {
                String expectedErrMsg = "Operação indisponível para este tipo de conta";

                userAccount.setUserAccountType(invalidType);

                when(driverLeaveCustomerStrategy.supports(invalidType)).thenThrow(new DomainValidationException(expectedErrMsg));

                DomainValidationException ex = assertThrows(DomainValidationException.class, () -> customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_LEAVE));

                assertEquals(expectedErrMsg, ex.getMessage());

                verifyNoMoreInteractions(driverLeaveCustomerStrategy);

                verifyNoInteractions(permissionsService, refreshTokenService, eventPublisher);
            }

            @Test
            void shouldPropagateExceptionWhenUnlinkFails() {
                RuntimeException rte = new RuntimeException("Erro ao desvincular o usuário do customer");

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(rte).when(driverLeaveCustomerStrategy).unlinkFromCustomer(userAccount);

                RuntimeException ex = assertThrows(RuntimeException.class, () -> customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_LEAVE));

                assertSame(rte, ex);
                assertEquals(UserAccountType.DRIVER, userAccount.getUserAccountType());

                verifyNoInteractions(permissionsService, refreshTokenService, eventPublisher);
            }

            @Test
            void shouldPropagateExceptionWhenPermissionAssignmentFails() {
                PermissionNotFoundException pnf = new PermissionNotFoundException("Permissão não encontrada");

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(pnf).when(permissionsService).assignPermissions(userAccount, UserAccountType.UNASSIGNED);

                PermissionNotFoundException ex = assertThrows(PermissionNotFoundException.class, () -> customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_LEAVE));

                assertSame(pnf, ex);
                assertEquals(UserAccountType.DRIVER, userAccount.getUserAccountType());

                verify(driverLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);

                verifyNoInteractions(refreshTokenService, eventPublisher);
            }

            @Test
            void shouldPropagateExceptionWhenSessionRevocationFails() {
                RuntimeException rte = new RuntimeException("Erro ao revogar as sessões do usuário");

                when(driverLeaveCustomerStrategy.supports(UserAccountType.DRIVER)).thenReturn(true);
                doThrow(rte).when(refreshTokenService).revokeAllForUser(userAccount.getId(), TokenRevokedReason.CUSTOMER_LEAVE);

                RuntimeException ex = assertThrows(RuntimeException.class, () -> customerMembershipService.resetToUnassigned(userAccount, TokenRevokedReason.CUSTOMER_LEAVE));

                assertSame(rte, ex);

                verify(driverLeaveCustomerStrategy, times(1)).unlinkFromCustomer(userAccount);
                verify(permissionsService, times(1)).assignPermissions(userAccount, UserAccountType.UNASSIGNED);

                verifyNoInteractions(eventPublisher);
            }
        }
    }
}
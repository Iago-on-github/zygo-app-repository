package com.travel_system.backend_app.security;

import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.exceptions.InvalidJwtAuthenticationToken;
import com.travel_system.backend_app.infrastructure.TenantContext;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.CustomerRepository;
import com.travel_system.backend_app.repository.RefreshTokenRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import com.travel_system.backend_app.security.dto.AccessTokenClaims;
import com.travel_system.backend_app.utils.CustomUserDetails;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static com.travel_system.backend_app.infrastructure.TenantContext.getCurrentTenant;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthenticationFilterTest {

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        customerId = UUID.randomUUID();

        userAccount = new UserAccount(
                UUID.randomUUID(),
                "user@email.com",
                "$2a$10$fakeHashedPasswordForTestsOnly1234567890abcdefghijk",
                UserAccountType.DRIVER,
                true,
                null,
                Instant.now().minus(30, ChronoUnit.DAYS),
                LocalDate.now().minusDays(30),
                Instant.now().minus(1, ChronoUnit.DAYS),
                null,
                null,
                null,
                null,
                Instant.now().minus(20, ChronoUnit.DAYS)
        );

        accessTokenClaims = new AccessTokenClaims(userAccount.getId(), List.of("ROLE_USER"), customerId, UUID.randomUUID(), Instant.now());

    }

    @AfterEach
    void tearDown() {
        TenantContext.removeCurrentTenant();
        SecurityContextHolder.clearContext();
    }

    @InjectMocks
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private UserProfileResolver userProfileResolver;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private CustomerRepository customerRepository;
    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private HandlerExceptionResolver handlerExceptionResolver;

    private UserAccount userAccount;
    private UUID customerId;

    private String token = "mock-valid-jwt-token";

    private AccessTokenClaims accessTokenClaims;

    private HttpServletRequest request = mock(HttpServletRequest.class);
    private HttpServletResponse response = mock(HttpServletResponse.class);
    private FilterChain filterChain = mock(FilterChain.class);

    @Nested    
    class doFilterInternal {

        @Test
        @DisplayName("deve permanecer como requisição anonoma caso não envie token")
        void shouldContinueAnonymouslyWhenThereIsNoToken() throws ServletException, IOException {
            when(jwtTokenProvider.resolveToken(request)).thenReturn(null);

            jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

            verify(jwtTokenProvider, times(1)).resolveToken(request);
            verifyNoMoreInteractions(jwtTokenProvider);

            verifyNoInteractions(refreshTokenRepository, userAccountRepository, customerRepository, userProfileResolver, handlerExceptionResolver);

            verify(filterChain, times(1)).doFilter(request, response);

            assertNull(SecurityContextHolder.getContext().getAuthentication());
        }

        @Nested
        @DisplayName("cenários de successo geral do método")
        class successCases {

            @Test
            @DisplayName("deve autenticar o usuário com o customer user details quando o token é válido")
            void shouldAuthenticateWithCustomUserDetailsWhenTokenIsValid() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(token);
                verify(userAccountRepository, times(1)).findById(userAccount.getId());

                Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

                assertTrue(authentication.isAuthenticated());
                assertEquals(CustomUserDetails.class, authentication.getPrincipal().getClass());
                assertEquals(userAccount.getEmail(), authentication.getName());
                assertNull(authentication.getCredentials());
            }

            @Test
            @DisplayName("deve usar as authorities do banco e não do token")
            void shouldUseAuthoritiesFromDatabaseNotFromToken() throws ServletException, IOException {
                userAccount.setPermissions(Set.of(new Permissions("ROLE_DRIVER")));

                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(token);
                verify(userAccountRepository, times(1)).findById(userAccount.getId());

                Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

                List<String> authorities = authentication.getAuthorities().stream()
                        .map(GrantedAuthority::getAuthority)
                        .toList();

                assertEquals(List.of("ROLE_DRIVER"), authorities);
                assertFalse(authorities.contains("ROLE_USER"));
            }

            @Test
            @DisplayName("deve checar a sessão antes de carregar o usuário")
            void shouldCheckSessionBeforeLoadingUser() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(token);
                verify(userAccountRepository, times(1)).findById(userAccount.getId());

                InOrder inOrder = inOrder(refreshTokenRepository, userAccountRepository);
                inOrder.verify(refreshTokenRepository, times(1)).existsByFamilyIdAndRevokedAtIsNull(any());
                inOrder.verify(userAccountRepository, times(1)).findById(any());
                

            }

            @Test
            @DisplayName("deve limpar o customerId após a requisição")
            void shouldClearTenantContextAfterRequest() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(customerId);

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                assertNull(TenantContext.getCurrentTenant());
            }

            @Test
            @DisplayName("deve limpar o CustomerId sempre que a Chain lançar exception")
            void shouldClearTenantContextEvenWhenChainThrows() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(customerId);

                AtomicReference<UUID> tenantDuringChain = new AtomicReference<>();

                doAnswer(invocation -> {
                    tenantDuringChain.set(TenantContext.getCurrentTenant());
                    throw new ServletException("falha na chain");
                }).when(filterChain).doFilter(request, response);

                assertThrows(ServletException.class, () -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                assertEquals(customerId, tenantDuringChain.get());
                assertNull(TenantContext.getCurrentTenant());

                verifyNoInteractions(handlerExceptionResolver);
            }
        }

        @Nested
        @DisplayName("cenários de falha a partir do token inválido. Garante que a requisição siga anonima")
        class invalidTokenCases {

            @ParameterizedTest
            @ValueSource(strings = {"", "token-invalido"})
            @DisplayName("deve permanecer anonimo quando o token é inválido")
            void shouldContinueAnonymouslyWhenTokenIsInvalid(String invalidToken) throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(invalidToken);
                when(jwtTokenProvider.decodeAccess(invalidToken)).thenThrow(new InvalidJwtAuthenticationToken("Token inválido ou expirado"));

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(invalidToken);
                verifyNoMoreInteractions(jwtTokenProvider);

                verify(filterChain, times(1)).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());

                verifyNoInteractions(refreshTokenRepository, userAccountRepository, handlerExceptionResolver);
            }

            @Test
            @DisplayName("deve permanecer anonimo quando a sessão é revogada")
            void shouldContinueAnonymouslyWhenSessionIsRevoked() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(false);

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(token);
                verify(refreshTokenRepository, times(1)).existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId());
                verifyNoMoreInteractions(jwtTokenProvider);

                verify(filterChain, times(1)).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());

                verifyNoInteractions(userAccountRepository, handlerExceptionResolver);
            }

            @Test
            void shouldContinueAnonymouslyWhenUserNoLongerExists() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(accessTokenClaims.userAccountId())).thenReturn(Optional.empty());

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(token);
                verify(refreshTokenRepository, times(1)).existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId());
                verify(userAccountRepository, times(1)).findById(accessTokenClaims.userAccountId());
                verifyNoMoreInteractions(jwtTokenProvider);

                verify(filterChain, times(1)).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());

                verifyNoInteractions(userProfileResolver, customerRepository, handlerExceptionResolver);
            }

            @Test
            void shouldContinueAnonymouslyWhenAccountIsAnonymized() throws ServletException, IOException {
                userAccount.setAnonymizedAt(Instant.now().minus(5, ChronoUnit.DAYS));

                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(jwtTokenProvider, times(1)).resolveToken(request);
                verify(jwtTokenProvider, times(1)).decodeAccess(token);
                verify(refreshTokenRepository, times(1)).existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId());
                verify(userAccountRepository, times(1)).findById(userAccount.getId());
                verifyNoMoreInteractions(jwtTokenProvider);

                verify(filterChain, times(1)).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());

                verifyNoInteractions(handlerExceptionResolver);
            }
        }

        @Nested
        @DisplayName("cenários de outros erros que não estão diretamente ligados aos tokens")
        class anotherErrCases {

            @Test
            @DisplayName("deve mandar para o handler de exception quando o Header esperado é inválido")
            void shouldDelegateToHandlerWhenImpersonationHeaderIsInvalid() throws ServletException, IOException {
                userAccount.setPermissions(Set.of(new Permissions("ROLE_PLATFORM_ADMIN")));
                userAccount.setUserAccountType(UserAccountType.PLATFORM_ADMINISTRATOR);

                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                when(request.getHeader("X-Customer-ID")).thenReturn("invalid-x-customer-id-header");

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(handlerExceptionResolver, times(1)).resolveException(eq(request), eq(response), isNull(), isA(DomainValidationException.class));

                verify(filterChain, never()).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());
                assertNull(TenantContext.getCurrentTenant());

                verifyNoInteractions(customerRepository, userProfileResolver);
            }

            @Test
            @DisplayName("deve mandar para o handler quando o customer informado no header não existir no banco")
            void shouldDelegateToHandlerWhenImpersonatedCustomerDoesNotExist() throws ServletException, IOException {
                userAccount.setPermissions(Set.of(new Permissions("ROLE_PLATFORM_ADMIN")));
                userAccount.setUserAccountType(UserAccountType.PLATFORM_ADMINISTRATOR);
                
                UUID customerId = UUID.randomUUID();

                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
                
                when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(customerId));
                when(customerRepository.existsById(customerId)).thenReturn(false);

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(handlerExceptionResolver, times(1)).resolveException(eq(request), eq(response), isNull(), isA(EntityNotFoundException.class));

                verify(filterChain, never()).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());
                assertNull(TenantContext.getCurrentTenant());

                verifyNoInteractions(userProfileResolver);
            }

            @Test
            @DisplayName("deve mandar para o hander quando o repositório falhar e lançar DataAccessResourceFailureException")
            void shouldDelegateToHandlerWhenRepositoryFails() throws ServletException, IOException {
                userAccount.setPermissions(Set.of(new Permissions("ROLE_PLATFORM_ADMIN")));
                userAccount.setUserAccountType(UserAccountType.PLATFORM_ADMINISTRATOR);

                UUID customerId = UUID.randomUUID();

                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(customerId));
                when(customerRepository.existsById(customerId)).thenThrow(DataAccessResourceFailureException.class);

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(handlerExceptionResolver, times(1)).resolveException(eq(request), eq(response), isNull(), isA(DataAccessResourceFailureException.class));

                verify(filterChain, never()).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());
                assertNull(TenantContext.getCurrentTenant());

                verifyNoInteractions(userProfileResolver);
            }

            @Test
            @DisplayName("deve limpar a autenticação quando a resolução do tenant falhar")
            void shouldClearAuthenticationWhenTenantResolutionFails() throws ServletException, IOException {
                when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
                when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
                when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
                when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));

                AtomicReference<Authentication> authenticationDuringResolution = new AtomicReference<>();

                when(userProfileResolver.resolveCustomerId(userAccount)).thenAnswer(invocation -> {
                    authenticationDuringResolution.set(SecurityContextHolder.getContext().getAuthentication());
                    throw new IllegalStateException("falha ao resolver o tenant");
                });

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                assertNotNull(authenticationDuringResolution.get());

                verify(handlerExceptionResolver, times(1)).resolveException(eq(request), eq(response), isNull(), isA(IllegalStateException.class));

                verify(filterChain, never()).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());
                assertNull(TenantContext.getCurrentTenant());

                verifyNoInteractions(customerRepository);
            }
        }

    }

    @Nested
    class resolveTenantContext {

        @BeforeEach
        void setUp() {
            when(jwtTokenProvider.resolveToken(request)).thenReturn(token);
            when(jwtTokenProvider.decodeAccess(token)).thenReturn(accessTokenClaims);
            when(refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId())).thenReturn(true);
            when(userAccountRepository.findById(userAccount.getId())).thenReturn(Optional.of(userAccount));
        }

        @Nested
        @DisplayName("cenários onde o usuário é um usuário comum (não é um adm da plataforma)")
        class commonUserCases {

            @Test
            @DisplayName("deve definir o tenant a partir do perfil do usuário comum")
            void shouldSetTenantFromProfileForRegularUser() throws ServletException, IOException {
                UUID customerId = UUID.randomUUID();

                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(customerId);

                AtomicReference<UUID> tenantDuringChain = new AtomicReference<>();

                doAnswer(invocation -> {
                    tenantDuringChain.set(TenantContext.getCurrentTenant());
                    return null;
                }).when(filterChain).doFilter(request, response);

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                assertEquals(customerId, tenantDuringChain.get());

                verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
                verify(filterChain, times(1)).doFilter(request, response);
                verify(request, never()).getHeader("X-Customer-ID");

                verifyNoInteractions(customerRepository, handlerExceptionResolver);
            }

            @Test
            @DisplayName("deve deixar o customerId vazio quando o user for Unassigned")
            void shouldLeaveTenantEmptyForUnassignedUser() throws ServletException, IOException {
                userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(null);

                AtomicReference<UUID> tenantDuringChain = new AtomicReference<>();

                doAnswer(invocationOnMock -> {
                    tenantDuringChain.set(TenantContext.getCurrentTenant());
                    return null;
                }).when(filterChain).doFilter(request, response);

                assertNull(tenantDuringChain.get());

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
                verify(filterChain, times(1)).doFilter(request, response);
                verify(request, never()).getHeader("X-Customer-ID");

                verifyNoInteractions(customerRepository, handlerExceptionResolver);

            }

            @Test
            @DisplayName("não deve aplicar a impersonação via header para um usuário regular")
            void shouldIgnoreImpersonationHeaderForRegularUser() throws ServletException, IOException {
                UUID profileCustomerId = UUID.randomUUID();
                UUID impersonatedCustomerId = UUID.randomUUID();

                // usuário comum tentando se passar por outro customer via header
                lenient().when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(impersonatedCustomerId));
                when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(profileCustomerId);

                AtomicReference<UUID> tenantDuringChain = new AtomicReference<>();

                doAnswer(invocation -> {
                    tenantDuringChain.set(TenantContext.getCurrentTenant());
                    return null;
                }).when(filterChain).doFilter(request, response);

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                assertEquals(profileCustomerId, tenantDuringChain.get());
                assertNotEquals(impersonatedCustomerId, tenantDuringChain.get());

                verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
                verify(filterChain, times(1)).doFilter(request, response);
                verify(request, never()).getHeader("X-Customer-ID");

                verifyNoInteractions(customerRepository, handlerExceptionResolver);
            }
        }

        @Nested
        @DisplayName("cenários onde o usuário é um administrador da plataforma")
        class platformAdminCases {

            @BeforeEach
            void setUp() {
                userAccount.setUserAccountType(UserAccountType.PLATFORM_ADMINISTRATOR);
                userAccount.setPermissions(Set.of(new Permissions("ROLE_PLATFORM_ADMIN")));
            }

            @ParameterizedTest
            @NullAndEmptySource
            @DisplayName("deve deixar o customerId vazio para quando o header não for informado")
            void shouldLeaveTenantEmptyForPlatformAdminWithoutHeader(String headerResponse) throws ServletException, IOException {
                when(request.getHeader("X-Customer-ID")).thenReturn(headerResponse);

                AtomicReference<UUID> customerIdDuringChain = new AtomicReference<>();

                doAnswer(inv -> {
                    customerIdDuringChain.set(getCurrentTenant());
                    return null;
                }).when(filterChain).doFilter(request, response);

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                assertNull(customerIdDuringChain.get());

                verify(filterChain, times(1)).doFilter(request, response);

                verifyNoInteractions(customerRepository);
            }

            @Test
            @DisplayName("deve realizar a impersonação do customerId para o administrador da plataforma com um header válido")
            void shouldSetImpersonatedTenantForPlatformAdminWithValidHeader() throws ServletException, IOException {
                UUID targetCustomerId = UUID.randomUUID();

                when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(targetCustomerId));
                when(customerRepository.existsById(targetCustomerId)).thenReturn(true);

                AtomicReference<UUID> customerDuringChain = new AtomicReference<>();

                doAnswer(inv -> {
                    customerDuringChain.set(TenantContext.getCurrentTenant());
                    return null;
                }).when(filterChain).doFilter(request, response);

                jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

                assertEquals(targetCustomerId, customerDuringChain.get());

                verify(customerRepository, times(1)).existsById(targetCustomerId);

                verifyNoInteractions(userProfileResolver, handlerExceptionResolver);
            }

            @Test
            @DisplayName("deve lançar exception quando o header não é do tipo UUID")
            void shouldThrowDomainValidationExceptionWhenHeaderIsNotUuid() throws ServletException, IOException {
                String invalidCustomerId = "not-a-uuid";

                when(request.getHeader("X-Customer-ID")).thenReturn(invalidCustomerId);

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(filterChain, never()).doFilter(request, response);
                assertNull(getCurrentTenant());

                verify(customerRepository, never()).existsById(any());

                verify(handlerExceptionResolver, times(1)).resolveException(eq(request), eq(response), isNull(), isA(DomainValidationException.class));

                verifyNoInteractions(userProfileResolver);
            }

            @Test
            @DisplayName("deve lançar exception quando o customer do header não existir")
            void shouldThrowEntityNotFoundExceptionWhenImpersonatedCustomerDoesNotExist() throws ServletException, IOException {
                UUID nonExistentCustomerId = UUID.randomUUID();

                when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(nonExistentCustomerId));
                when(customerRepository.existsById(nonExistentCustomerId)).thenReturn(false);

                assertDoesNotThrow(() -> jwtAuthenticationFilter.doFilterInternal(request, response, filterChain));

                verify(customerRepository, times(1)).existsById(nonExistentCustomerId);

                verify(handlerExceptionResolver, times(1)).resolveException(eq(request), eq(response), isNull(), isA(EntityNotFoundException.class));

                verify(filterChain, never()).doFilter(request, response);

                assertNull(SecurityContextHolder.getContext().getAuthentication());
                assertNull(getCurrentTenant());

                verifyNoInteractions(userProfileResolver);
            }
        }

        @Test
        @DisplayName("deve tratar como usuário comum quando o tipo é PLATFORM_ADMINISTRATOR mas a role de admin está ausente")
        void shouldTreatAsRegularUserWhenTypeIsPlatformAdminButRoleIsMissing() throws ServletException, IOException {
            userAccount.setUserAccountType(UserAccountType.PLATFORM_ADMINISTRATOR);
            userAccount.setPermissions(Set.of(new Permissions("ROLE_USER")));

            UUID profileCustomerId = UUID.randomUUID();
            UUID impersonatedCustomerId = UUID.randomUUID();

            lenient().when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(impersonatedCustomerId));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(profileCustomerId);

            AtomicReference<UUID> tenantDuringChain = new AtomicReference<>();

            doAnswer(invocation -> {
                tenantDuringChain.set(TenantContext.getCurrentTenant());
                return null;
            }).when(filterChain).doFilter(request, response);

            jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

            assertEquals(profileCustomerId, tenantDuringChain.get());

            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
            verify(request, never()).getHeader("X-Customer-ID");

            verifyNoInteractions(customerRepository, handlerExceptionResolver);
        }

        @Test
        @DisplayName("deve tratar como usuário comum quando possui a role de admin mas o tipo não é PLATFORM_ADMINISTRATOR")
        void shouldTreatAsRegularUserWhenRoleIsPlatformAdminButTypeIsDifferent() throws ServletException, IOException {
            userAccount.setUserAccountType(UserAccountType.DRIVER);
            userAccount.setPermissions(Set.of(new Permissions("ROLE_PLATFORM_ADMIN")));

            UUID profileCustomerId = UUID.randomUUID();
            UUID impersonatedCustomerId = UUID.randomUUID();

            lenient().when(request.getHeader("X-Customer-ID")).thenReturn(String.valueOf(impersonatedCustomerId));
            when(userProfileResolver.resolveCustomerId(userAccount)).thenReturn(profileCustomerId);

            AtomicReference<UUID> tenantDuringChain = new AtomicReference<>();

            doAnswer(invocation -> {
                tenantDuringChain.set(TenantContext.getCurrentTenant());
                return null;
            }).when(filterChain).doFilter(request, response);

            jwtAuthenticationFilter.doFilterInternal(request, response, filterChain);

            assertEquals(profileCustomerId, tenantDuringChain.get());

            verify(userProfileResolver, times(1)).resolveCustomerId(userAccount);
            verify(request, never()).getHeader("X-Customer-ID");

            verifyNoInteractions(customerRepository, handlerExceptionResolver);
        }
    }
}
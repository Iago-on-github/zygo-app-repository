package com.travel_system.backend_app.security;

import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.exceptions.InvalidJwtAuthenticationToken;
import com.travel_system.backend_app.infrastructure.TenantContext;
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
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.isPlatformAdmin;

public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserProfileResolver userProfileResolver;

    private final RefreshTokenRepository refreshTokenRepository;
    private final CustomerRepository customerRepository;
    private final UserAccountRepository userAccountRepository;

    private final HandlerExceptionResolver handlerExceptionResolver;

    public JwtAuthenticationFilter(JwtTokenProvider jwtTokenProvider, UserProfileResolver userProfileResolver, RefreshTokenRepository refreshTokenRepository, CustomerRepository customerRepository, UserAccountRepository userAccountRepository, @Qualifier("handlerExceptionResolver") HandlerExceptionResolver handlerExceptionResolver) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userProfileResolver = userProfileResolver;
        this.refreshTokenRepository = refreshTokenRepository;
        this.customerRepository = customerRepository;
        this.userAccountRepository = userAccountRepository;
        this.handlerExceptionResolver = handlerExceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        try {
            try {
                String token = jwtTokenProvider.resolveToken(request);
                if (token != null) {
                    AccessTokenClaims accessTokenClaims = jwtTokenProvider.decodeAccess(token);

                    if (accessTokenClaims.sessionId() == null) {
                        throw new InvalidJwtAuthenticationToken("Token inválido ou expirado");
                    }

                    // realiza a checagem de familiyId (sessionId) para cobrir casos como logout, troca de senha, reuso e anonimações
                    // resolvendo o tempo remanescente do accessToken
                    boolean isSessionActive = refreshTokenRepository.existsByFamilyIdAndRevokedAtIsNull(accessTokenClaims.sessionId());

                    if (!isSessionActive) {
                        throw new InvalidJwtAuthenticationToken("Token inválido ou expirado");
                    }

                    UserAccount userAccount = userAccountRepository.findById(accessTokenClaims.userAccountId())
                            .orElseThrow(() -> new EntityNotFoundException("Usuário não encontrado"));

                    if (userAccount.getAnonymizedAt() != null) {
                        throw new InvalidJwtAuthenticationToken("Token inválido ou expirado");
                    }

                    CustomUserDetails principal = new CustomUserDetails(userAccount);
                    Authentication authentication = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                    // processa e define o tenant (seja por Token ou por impersonação)
                    resolveTenantContext(userAccount, request);
                }

            } catch (InvalidJwtAuthenticationToken e) {
                /*
                * token inválido, expirado, sessão revogada, usuário inexistente ou anonimizado
                * */

                SecurityContextHolder.clearContext();
            } catch (Exception e) {
                SecurityContextHolder.clearContext();

                // qualquer outro tipo de exception resolve pelo handler para que chegem ao controlleradvice e sejam lançadas com seus status orginais
                handlerExceptionResolver.resolveException(request, response, null, e);

                return;
            }

            filterChain.doFilter(request, response);

        } finally {
            // limpeza do ThreadLocal ao final da execução da Thread
            TenantContext.removeCurrentTenant();
        }
    }

    protected void resolveTenantContext(UserAccount userAccount, HttpServletRequest request) {
        boolean hasPlatformAdminRole = userAccount.getPermissions().stream().anyMatch(p -> p.getDescription().equals("ROLE_PLATFORM_ADMIN"));

        // platformAdmin atuando em um Customer específico
        if (userAccount.getUserAccountType() == UserAccountType.PLATFORM_ADMINISTRATOR && hasPlatformAdminRole) {
            String impersonatedTenantHeader = request.getHeader("X-Customer-ID");

            if (impersonatedTenantHeader != null && !impersonatedTenantHeader.isBlank()) {
                try {
                    UUID customerId = UUID.fromString(impersonatedTenantHeader);

                    if (!customerRepository.existsById(customerId)) {
                        throw new EntityNotFoundException(
                                "Customer provido do header não existe"
                        );
                    }

                    TenantContext.setCurrentTenant(customerId);
                    return;

                } catch (IllegalArgumentException e) {
                    throw new DomainValidationException(
                            "Header 'X-Customer-ID' inválido"
                    );
                }
            }

            // platformAdmin sem impersonação permanece sem tenant
            return;
        }

        /*
         * Usuário comum:
         * o JWT identifica a UserAccount, mas não é a fonte do customerId
         */
        UUID customerId = userProfileResolver.resolveCustomerId(userAccount);

        System.out.println("customerId from resolveTenantContext: " + customerId);

        /*
         * UNASSIGNED: ainda não possui perfil/Customer.
         */
        if (customerId == null) {
            TenantContext.removeCurrentTenant();
            return;
        }

        TenantContext.setCurrentTenant(customerId);
    }
}

/*
 * GUIDE DOC:
 *
 * tenant = Usuário/entidade de persistência e isolada por cliente, extends de BaseTenantEntity
 * platformAdmin = Super admin restritos apenas aos devs do Zyggo
 * impersonação = quando alguém tenta de passar por outra pessoa, nesse caso, um usuário por outro. O HEADER "X-Customer-ID" cobre esse cenário
 *
 * metodo "resolveTenantContext" = realiza o processamento de verificação de Tenants
 *
 * TESTES: INSOMNIA / POSTMAN / BRUNO
 * é necessário que, em requisições para Tenants, o header contenha "X-Customer-ID".
 * para reqs de PltaformAdmin não deve ser inserido esse header
 *
 * */

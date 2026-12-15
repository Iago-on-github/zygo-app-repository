package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.PermissionNotFoundException;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.repository.PermissionsRepository;
import com.travel_system.backend_app.security.JwtTokenProvider;
import com.travel_system.backend_app.exceptions.DomainValidationException;
import com.travel_system.backend_app.interfaces.LeaveCustomerStrategy;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.security.AuthTokens;
import com.travel_system.backend_app.model.enums.SensitiveOperationType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.security.dto.IssuedTokens;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CustomerMembershipService {

    private final List<LeaveCustomerStrategy> strategies;

    private final UserAccountRepository userAccountRepository;

    private final PermissionsService permissionsService;
    private final RefreshTokenService refreshTokenService;
    private final JwtTokenProvider jwtTokenProvider;
    private final SetupAuthenticationService setupAuthenticationService;

    public CustomerMembershipService(List<LeaveCustomerStrategy> strategies, UserAccountRepository userAccountRepository, PermissionsService permissionsService, RefreshTokenService refreshTokenService, JwtTokenProvider jwtTokenProvider, SetupAuthenticationService setupAuthenticationService) {
        this.strategies = strategies;
        this.userAccountRepository = userAccountRepository;
        this.permissionsService = permissionsService;
        this.refreshTokenService = refreshTokenService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.setupAuthenticationService = setupAuthenticationService;
    }

    @Transactional
    public AuthTokens leaveCustomer(String authenticatedUserEmail) {
        UserAccount userAccount = userAccountRepository.findByEmailForUpdate(authenticatedUserEmail)
                .orElseThrow(() -> new AccessDeniedException("Usuário não autenticado"));

        // busca pelo tipo da conta a ser removida do customer
        // qualquer tipo da entidade de domínio é aceito, menos UNASSIGNED
        LeaveCustomerStrategy strategy  = strategies.stream()
                .filter(s -> s.supports(userAccount.getUserAccountType()))
                .findFirst()
                .orElseThrow(() -> new DomainValidationException("Operação indisponível para este tipo de conta"));

        strategy.validateLeave(userAccount);

        // pede a senha novamente
        setupAuthenticationService.consumeSensitiveOperationPermission(authenticatedUserEmail, SensitiveOperationType.LEAVE_CUSTOMER);

        // realiza a remoção dos dados do driver preservando nome e alguns outros p/ histórico
        strategy.unlinkFromCustomer(userAccount);

        permissionsService.assignPermissions(userAccount, UserAccountType.UNASSIGNED);

        userAccount.setUserAccountType(UserAccountType.UNASSIGNED);

        List<String> roles = userAccount.getPermissions().stream()
                .map(Permissions::getDescription).toList();

        // gera nova session e derruba a atual (que carrega o customerId antigo) e emite tokens sem customer
        RefreshTokenService.RefreshSession session = refreshTokenService.startSession(userAccount.getId());
        IssuedTokens tokens = jwtTokenProvider.issueTokens(userAccount.getId(), roles, null, session);

        return new AuthTokens(tokens.accessToken(), tokens.refreshToken());
    }
}

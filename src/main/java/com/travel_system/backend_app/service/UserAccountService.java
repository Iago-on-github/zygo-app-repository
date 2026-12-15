package com.travel_system.backend_app.service;

import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.dtos.ownApi.AccessRestrictionSummary;
import com.travel_system.backend_app.model.dtos.ownApi.RestrictionSubject;
import com.travel_system.backend_app.model.dtos.ownApi.RestrictionsResponseDTO;
import com.travel_system.backend_app.model.dtos.security.AuthTokens;
import com.travel_system.backend_app.model.enums.RestrictionLevel;
import com.travel_system.backend_app.model.enums.TokenRevokedReason;
import com.travel_system.backend_app.repository.UserAccountRepository;
import com.travel_system.backend_app.resolvers.RestrictionSubjectResolver;
import com.travel_system.backend_app.resolvers.UserProfileResolver;
import com.travel_system.backend_app.service.profilePicture.UserProfilePictureService;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserEmail;
import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserUUID;

/*
* açoes pode de um usuário em sua própria conta
*
* usado como delegador em services com muita lógica envolvida
* */

@Service
public class UserAccountService {

    private final UserProfilePictureService userProfilePictureService;
    private final AccountDeletionService accountDeletionService;
    private final CustomerMembershipService customerMembershipService;
    private final RefreshTokenService refreshTokenService;
    private final CustomerTimeService customerTimeService;

    private final RestrictionSubjectResolver restrictionSubjectResolver;
    private final AccessRestrictionService accessRestrictionService;

    public UserAccountService(UserProfilePictureService userProfilePictureService, AccountDeletionService accountDeletionService, CustomerMembershipService customerMembershipService, RefreshTokenService refreshTokenService, CustomerTimeService customerTimeService, RestrictionSubjectResolver restrictionSubjectResolver, AccessRestrictionService accessRestrictionService) {
        this.userProfilePictureService = userProfilePictureService;
        this.accountDeletionService = accountDeletionService;
        this.customerMembershipService = customerMembershipService;
        this.refreshTokenService = refreshTokenService;
        this.customerTimeService = customerTimeService;
        this.restrictionSubjectResolver = restrictionSubjectResolver;
        this.accessRestrictionService = accessRestrictionService;
    }

    public void deleteAccount() {
        UUID userAccountId = getAuthenticatedUserUUID()
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        accountDeletionService.deleteMyself(userAccountId);
    }

    public void updateMyProfilePicture(MultipartFile file) throws IOException {
        UUID userAccountId = getAuthenticatedUserUUID()
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        userProfilePictureService.updateMyProfilePicture(userAccountId, file);
    }

    public void deleteMyProfilePicture() {
        UUID userAccountId = getAuthenticatedUserUUID()
                .orElseThrow(() -> new EntityNotFoundException("Conta não encontrada"));

        userProfilePictureService.deleteMyProfilePicture(userAccountId);
    }


    public AuthTokens leaveCustomer() {
        String authenticatedUserEmail = getAuthenticatedUserEmail();

        return customerMembershipService.leaveCustomer(authenticatedUserEmail);
    }

    public RestrictionsResponseDTO getMyRestrictions() {
        RestrictionsResponseDTO empty = new RestrictionsResponseDTO(RestrictionLevel.NONE, List.of(), Set.of());

        Optional<UUID> userAccountId = getAuthenticatedUserUUID();

        if (userAccountId.isEmpty()) {
            return empty;
        }

        Optional<RestrictionSubject> subject = restrictionSubjectResolver.buildRestrictionSubject(userAccountId.get());

        // se vazio são administradores, plataforma ou contas sem customer
        if (subject.isEmpty()) {
            return empty;
        }

        AccessRestrictionSummary summary = accessRestrictionService.getSummary(subject.get());

        return new RestrictionsResponseDTO(summary.lvl(), summary.restrictions(), summary.blockedCategories());
    }

    // muda a senha do user e realiza o revoke da sessão
    public void changePassword(UserAccount userAccount, String encodedPassword) {
        userAccount.setPassword(encodedPassword);
        userAccount.setPasswordChanged(customerTimeService.instant());

        refreshTokenService.revokeAllForUser(userAccount.getId(), TokenRevokedReason.PASSWORD_CHANGED);
    }
}

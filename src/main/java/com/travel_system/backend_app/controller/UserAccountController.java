package com.travel_system.backend_app.controller;

import com.travel_system.backend_app.annotations.RequireAccess;
import com.travel_system.backend_app.model.dtos.ownApi.AccessRestrictionSummary;
import com.travel_system.backend_app.model.dtos.ownApi.RestrictionSubject;
import com.travel_system.backend_app.model.dtos.ownApi.RestrictionsResponseDTO;
import com.travel_system.backend_app.model.dtos.security.AuthTokens;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.RestrictionLevel;
import com.travel_system.backend_app.resolvers.RestrictionSubjectResolver;
import com.travel_system.backend_app.service.AccessRestrictionService;
import com.travel_system.backend_app.service.UserAccountService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.travel_system.backend_app.resolvers.AuthenticatedUserResolver.getAuthenticatedUserUUID;

@RestController
@RequestMapping("/v1/account")
@RequireAccess(AccessCategory.OWN_ACCOUNT)
public class UserAccountController {

    private final UserAccountService userAccountService;

    public UserAccountController(UserAccountService userAccountService) {
        this.userAccountService = userAccountService;
    }

    @DeleteMapping("/delete")
    public ResponseEntity<Void> deleteAccount() {
        userAccountService.deleteAccount();

        return ResponseEntity.noContent().build();
    }

    @RequireAccess(AccessCategory.DOCUMENTS)
    @PutMapping(value = "/picture-update", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> updateProfilePicture(@RequestParam("file") MultipartFile file) throws IOException {
        userAccountService.updateMyProfilePicture(file);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping(value = "/picture-delete")
    public ResponseEntity<Void> deleteProfilePicture() {
        userAccountService.deleteMyProfilePicture();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/customer-leave")
    public ResponseEntity<AuthTokens> leaveCustomer() {
        return ResponseEntity.ok().body(userAccountService.leaveCustomer());
    }

    @GetMapping("/my-restrictions")
    public ResponseEntity<RestrictionsResponseDTO> getMyRestrictions() {
        return ResponseEntity.ok().body(userAccountService.getMyRestrictions());
    }


}

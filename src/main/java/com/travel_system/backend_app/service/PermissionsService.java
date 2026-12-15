package com.travel_system.backend_app.service;

import com.travel_system.backend_app.exceptions.PermissionNotFoundException;
import com.travel_system.backend_app.model.Permissions;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.model.enums.TargetUserType;
import com.travel_system.backend_app.model.enums.UserAccountType;
import com.travel_system.backend_app.repository.PermissionsRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class PermissionsService {

    private final UserAccountRepository userAccountRepository;
    private final PermissionsRepository permissionsRepository;

    public PermissionsService(UserAccountRepository userAccountRepository, PermissionsRepository permissionsRepository) {
        this.userAccountRepository = userAccountRepository;
        this.permissionsRepository = permissionsRepository;
    }

    @Transactional
    public void assignPermissions(UserAccount expectedUserAccount, UserAccountType userAccountType) {
        String role = userAccountType.getRole();

        Permissions perm = permissionsRepository.findByDescription(role)
                .orElseThrow(() -> new PermissionNotFoundException("Permissão não encontrada"));

        expectedUserAccount.getPermissions().clear();
        expectedUserAccount.getPermissions().add(perm);

        userAccountRepository.save(expectedUserAccount);
    }

}

package com.travel_system.backend_app.controller;

import com.travel_system.backend_app.annotations.RequireAccess;
import com.travel_system.backend_app.model.dtos.notifications.WebFirebaseTokenRequestDTO;
import com.travel_system.backend_app.model.enums.AccessCategory;
import com.travel_system.backend_app.model.enums.Platform;
import com.travel_system.backend_app.utils.FirebaseNotificationSender;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/notifications")
@RequireAccess(AccessCategory.OWN_ACCOUNT)
public class FirebaseNotificationController {
    private final FirebaseNotificationSender firebaseNotificationSender;

    public FirebaseNotificationController(FirebaseNotificationSender firebaseNotificationSender) {
        this.firebaseNotificationSender = firebaseNotificationSender;
    }

    @PostMapping
    public ResponseEntity<Void> manageUserToken(@Valid @RequestBody WebFirebaseTokenRequestDTO dto) {
        firebaseNotificationSender.manageUserToken(dto);

        return ResponseEntity.accepted().build();
    }
}

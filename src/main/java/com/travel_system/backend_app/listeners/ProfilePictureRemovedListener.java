package com.travel_system.backend_app.listeners;

import com.travel_system.backend_app.events.ProfilePictureRemovedEvent;
import com.travel_system.backend_app.service.profilePicture.UserProfilePictureService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ProfilePictureRemovedListener {

    private final UserProfilePictureService userProfilePictureService;

    public ProfilePictureRemovedListener(UserProfilePictureService userProfilePictureService) {
        this.userProfilePictureService = userProfilePictureService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void deleteUserProfilePictureByKey(ProfilePictureRemovedEvent event) {
        userProfilePictureService.deleteUserProfilePictureByKey(event.key());
    }
}

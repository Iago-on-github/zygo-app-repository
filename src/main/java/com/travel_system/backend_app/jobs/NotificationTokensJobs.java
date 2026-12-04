package com.travel_system.backend_app.jobs;

import com.travel_system.backend_app.config.constants.GlobalAppConstants;
import com.travel_system.backend_app.config.constants.SchedulerConstraints;
import com.travel_system.backend_app.model.PushNotificationDeviceToken;
import com.travel_system.backend_app.model.UserAccount;
import com.travel_system.backend_app.repository.PushNotificationDeviceTokenRepository;
import com.travel_system.backend_app.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Component
public class NotificationTokensJobs {
    private final Logger log = LoggerFactory.getLogger(NotificationTokensJobs.class);

    private final PushNotificationDeviceTokenRepository tokenRepository;

    private final Clock clock;

    private static final long DEACTIVATED_RETENTION_DAYS = 31;
    private static final long STALE_TOKEN_DAYS = 61;

    public NotificationTokensJobs(PushNotificationDeviceTokenRepository tokenRepository, Clock clock) {
        this.tokenRepository = tokenRepository;
        this.clock = clock;
    }

    // limpa dos tokens inativos no sistema todos os dias 1h da manhã
    @Scheduled(cron = "0 0 1 * * * ", zone = SchedulerConstraints.SCHEDULER_ZONE)
    public void clearInactiveUserFCMTokens() {
        Instant now = clock.instant();

        try {
            int deactivated = tokenRepository.deleteDeactivatedBefore(now.minus(DEACTIVATED_RETENTION_DAYS, ChronoUnit.DAYS));
            int staleBefore = tokenRepository.deleteStaleBefore(now.minus(STALE_TOKEN_DAYS, ChronoUnit.DAYS));

            log.info("[clearNotificationTokens] - {} tokens desativados e {} tokens antigos removidos", deactivated, staleBefore);

        } catch (Exception e) {
            log.error("[clearNotificationTokens] - falha na limpeza dos tokens", e);

        }
    }
}

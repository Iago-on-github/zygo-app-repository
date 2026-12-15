package com.travel_system.backend_app.jobs;

import com.travel_system.backend_app.repository.RefreshTokenRepository;
import com.travel_system.backend_app.service.CustomerTimeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class RefreshTokenJobs {
    private final Logger log = LoggerFactory.getLogger(RefreshTokenJobs.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final CustomerTimeService customerTimeService;

    public RefreshTokenJobs(RefreshTokenRepository refreshTokenRepository, CustomerTimeService customerTimeService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.customerTimeService = customerTimeService;
    }

    /*
     * limpeza diária dos registros expirados
     * */
    @Scheduled(cron = "${jwt.refresh-cleanup-cron:0 0 4 * * *}")
    @Transactional
    public void deleteExpired() {
        int deleted = refreshTokenRepository.deleteExpired(customerTimeService.instant());

        log.info("Limpeza de refresh tokens expirados: {} registros removidos", deleted);
    }
}

package com.travel_system.backend_app.model.enums;

/*
 * representa o motivo de cada restrição para o front orientar corretamente
 * */

public enum RestrictionCode {
    REGISTRATION_RENEWAL_WINDOW_OPEN(RestrictionPhase.WARNING),
    REGISTRATION_IN_GRACE(RestrictionPhase.WARNING),
    REGISTRATION_RESUBMIT_REQUIRED(RestrictionPhase.WARNING),

    REGISTRATION_PENDING(RestrictionPhase.BLOCK),
    REGISTRATION_EXPIRED(RestrictionPhase.BLOCK),
    REGISTRATION_CLOSED(RestrictionPhase.BLOCK),
    REGISTRATION_MISSING(RestrictionPhase.BLOCK),

    MINOR_WITHOUT_RESPONSIBLE(RestrictionPhase.BLOCK);

    private final RestrictionPhase phase;

    RestrictionCode(RestrictionPhase phase) {
        this.phase = phase;
    }
}

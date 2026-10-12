package org.backend.application.enums;

import java.util.EnumSet;
import java.util.Set;

public enum ApplicationStatus {
    APPLIED,
    REVIEWING,
    INTERVIEW,
    OFFER,
    HIRED,
    REJECTED,
    WITHDRAWN;

    public boolean isTerminal() {
        return this == HIRED || this == REJECTED || this == WITHDRAWN;
    }

    public Set<ApplicationStatus> employerTargets() {
        return switch (this) {
            case APPLIED -> EnumSet.of(REVIEWING, INTERVIEW, REJECTED);
            case REVIEWING -> EnumSet.of(INTERVIEW, REJECTED);
            case INTERVIEW -> EnumSet.of(OFFER, REJECTED);
            case OFFER -> EnumSet.of(HIRED, REJECTED);
            default -> EnumSet.noneOf(ApplicationStatus.class);
        };
    }

    public String labelKey() {
        return "APPLICATION_STATUS_" + name();
    }
}

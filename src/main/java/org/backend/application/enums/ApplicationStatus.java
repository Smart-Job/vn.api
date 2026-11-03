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

    /**
     * Trạng thái NTD được chuyển tay. Không có INTERVIEW: đơn chỉ vào INTERVIEW khi NTD tạo lịch phỏng vấn.
     * Không có HIRED: đơn chỉ vào HIRED khi ứng viên chấp nhận đề nghị.
     */
    public Set<ApplicationStatus> employerTargets() {
        return switch (this) {
            case APPLIED -> EnumSet.of(REVIEWING, REJECTED);
            case REVIEWING -> EnumSet.of(REJECTED);
            case INTERVIEW -> EnumSet.of(OFFER, REJECTED);
            case OFFER -> EnumSet.of(REJECTED);
            default -> EnumSet.noneOf(ApplicationStatus.class);
        };
    }

    public String labelKey() {
        return "APPLICATION_STATUS_" + name();
    }
}

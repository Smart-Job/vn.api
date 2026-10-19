package org.backend.interview.enums;

import java.util.EnumSet;
import java.util.Set;

public enum InterviewStatus {
    SCHEDULED,
    CONFIRMED,
    RESCHEDULE_REQUESTED,
    DECLINED,
    CANCELLED,
    COMPLETED,
    NO_SHOW;

    public static final Set<InterviewStatus> OPEN = EnumSet.of(SCHEDULED, CONFIRMED, RESCHEDULE_REQUESTED);

    public boolean isOpen() {
        return OPEN.contains(this);
    }

    public boolean isTerminal() {
        return !isOpen();
    }

    /** Giờ phỏng vấn đã chốt: được vào phòng, đánh dấu hoàn thành / vắng mặt, đề xuất giờ khác. */
    public boolean canJoin() {
        return this == SCHEDULED || this == CONFIRMED;
    }

    /** Bảng chuyển trạng thái mục 4.3 (không xét tác nhân). SCHEDULED → SCHEDULED là NTD dời lịch. */
    public Set<InterviewStatus> targets() {
        return switch (this) {
            case SCHEDULED -> EnumSet.of(SCHEDULED, CONFIRMED, RESCHEDULE_REQUESTED, DECLINED, CANCELLED, COMPLETED, NO_SHOW);
            case CONFIRMED -> EnumSet.of(SCHEDULED, RESCHEDULE_REQUESTED, DECLINED, CANCELLED, COMPLETED, NO_SHOW);
            case RESCHEDULE_REQUESTED -> EnumSet.of(SCHEDULED, CONFIRMED, DECLINED, CANCELLED);
            default -> EnumSet.noneOf(InterviewStatus.class);
        };
    }

    public boolean canTransitionTo(InterviewStatus target) {
        return targets().contains(target);
    }

    public String labelKey() {
        return "INTERVIEW_STATUS_" + name();
    }
}

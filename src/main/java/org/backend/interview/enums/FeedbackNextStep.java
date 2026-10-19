package org.backend.interview.enums;

public enum FeedbackNextStep {
    NEXT_ROUND,
    OFFER,
    REJECT,
    DECIDE_LATER;

    /** IR-54: NEXT_ROUND, OFFER chỉ đi với PASS; REJECT chỉ đi với FAIL; DECIDE_LATER đi với cả hai. */
    public boolean allows(InterviewResult result) {
        return switch (this) {
            case NEXT_ROUND, OFFER -> result == InterviewResult.PASS;
            case REJECT -> result == InterviewResult.FAIL;
            case DECIDE_LATER -> result != null;
        };
    }

    /** Bước tiếp theo làm đổi trạng thái đơn. */
    public boolean changesApplication() {
        return this == OFFER || this == REJECT;
    }
}

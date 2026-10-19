package org.backend.interview.enums;

public enum InterviewAction {
    INVITED,
    RESCHEDULED,
    UPDATED,
    CONFIRMED,
    DECLINED,
    CANCELLED,
    RESCHEDULE_REQUESTED,
    RESCHEDULE_ACCEPTED,
    RESCHEDULE_REJECTED,
    /** Buổi kết thúc (hoàn thành, vắng mặt, hệ thống hủy): đóng phòng + đối soát, không gửi email. */
    ENDED
}

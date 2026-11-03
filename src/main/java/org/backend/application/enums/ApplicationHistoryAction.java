package org.backend.application.enums;

public enum ApplicationHistoryAction {
    SUBMITTED,
    STATUS_CHANGED,
    RESUME_CHANGED,
    WITHDRAWN,
    /** NTD gửi / gửi lại đề nghị làm việc. */
    OFFER_SENT,
    /** Chỉ dùng cho sự kiện; lịch sử ghi STATUS_CHANGED OFFER → HIRED do ứng viên. */
    OFFER_ACCEPTED,
    /** Chỉ dùng cho sự kiện; lịch sử ghi STATUS_CHANGED OFFER → REJECTED do ứng viên. */
    OFFER_DECLINED
}

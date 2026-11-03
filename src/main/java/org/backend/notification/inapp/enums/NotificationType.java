package org.backend.notification.inapp.enums;

import lombok.Getter;

/**
 * Loại thông báo trong ứng dụng. Tiêu đề / nội dung lấy từ i18n {@code NOTIFICATION_<TYPE>_TITLE} và
 * {@code NOTIFICATION_<TYPE>_CONTENT}, tham số theo vị trí ({0}, {1}...) ghi cạnh từng loại.
 */
@Getter
public enum NotificationType {
    /** Ứng viên: {0} tin, {1} công ty. */
    APPLICATION_SUBMITTED(NotificationTargetType.APPLICATION),
    /** Nhà tuyển dụng: {0} ứng viên, {1} tin. */
    APPLICATION_NEW_CANDIDATE(NotificationTargetType.APPLICATION),
    /** Ứng viên: {0} tin, {1} công ty, {2} trạng thái mới. */
    APPLICATION_STATUS_CHANGED(NotificationTargetType.APPLICATION),
    /** Nhà tuyển dụng: {0} ứng viên, {1} tin. */
    APPLICATION_WITHDRAWN(NotificationTargetType.APPLICATION),
    /** Ứng viên: {0} vị trí, {1} công ty, {2} hạn phản hồi. */
    OFFER_SENT(NotificationTargetType.APPLICATION),
    /** Nhà tuyển dụng: {0} ứng viên, {1} tin. */
    OFFER_ACCEPTED(NotificationTargetType.APPLICATION),
    OFFER_DECLINED(NotificationTargetType.APPLICATION),

    /** Ứng viên: {0} tin, {1} công ty, {2} thời gian. */
    INTERVIEW_INVITED(NotificationTargetType.INTERVIEW),
    INTERVIEW_RESCHEDULED(NotificationTargetType.INTERVIEW),
    INTERVIEW_UPDATED(NotificationTargetType.INTERVIEW),
    INTERVIEW_RESCHEDULE_ACCEPTED(NotificationTargetType.INTERVIEW),
    INTERVIEW_RESCHEDULE_REJECTED(NotificationTargetType.INTERVIEW),
    INTERVIEW_CANCELLED(NotificationTargetType.INTERVIEW),
    /** Nhà tuyển dụng: {0} ứng viên, {1} tin, {2} thời gian. */
    INTERVIEW_CONFIRMED(NotificationTargetType.INTERVIEW),
    INTERVIEW_DECLINED(NotificationTargetType.INTERVIEW),
    INTERVIEW_RESCHEDULE_REQUESTED(NotificationTargetType.INTERVIEW),
    /** Cả hai bên: {0} tin, {1} người còn lại (công ty hoặc ứng viên), {2} thời gian. */
    INTERVIEW_REMINDER(NotificationTargetType.INTERVIEW),

    /** {0} gói, {1} hạn dùng. */
    SUBSCRIPTION_ACTIVATED(NotificationTargetType.SUBSCRIPTION),
    SUBSCRIPTION_EXPIRING(NotificationTargetType.SUBSCRIPTION),
    /** {0} gói. */
    SUBSCRIPTION_EXPIRED(NotificationTargetType.SUBSCRIPTION),
    /** {0} ứng viên, {1} số phút vượt hạn mức. */
    CALL_MINUTES_SHORTFALL(NotificationTargetType.SUBSCRIPTION),
    /** {0} tin, {1} hạn hiển thị. */
    POST_EXPIRING(NotificationTargetType.POST),
    /** {0} tin. */
    FEATURED_ENDED(NotificationTargetType.POST);

    private final NotificationTargetType targetType;

    NotificationType(NotificationTargetType targetType) {
        this.targetType = targetType;
    }

    public String titleKey() {
        return "NOTIFICATION_" + name() + "_TITLE";
    }

    public String contentKey() {
        return "NOTIFICATION_" + name() + "_CONTENT";
    }
}

package org.backend.application.service;

import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationStatus;
import org.backend.user.entity.User;

import java.util.Set;

public interface ApplicationStatusService {

    /**
     * Đổi trạng thái đơn và ghi lịch sử. Người gọi tự kiểm tra luật chuyển trạng thái của mình.
     * Chuyển sang OFFER phải qua {@link #canOffer}; chuyển sang REJECTED thì kiểm tra mã lý do. Rời OFFER thì đóng
     * đề nghị đang chờ: HIRED → ACCEPTED, REJECTED do ứng viên → DECLINED, còn lại → CANCELLED.
     *
     * @param note         lời nhắn từ chối (khi REJECTED) hoặc ghi chú lịch sử
     * @param publishEvent phát {@code ApplicationEvent(STATUS_CHANGED)} để gửi email cho ứng viên
     */
    Application change(Application application, ApplicationStatus target, ApplicationActorType actorType, User actor,
                       String reasonCode, String note, boolean shared, boolean publishEvent);

    /**
     * Đơn đủ điều kiện sang OFFER: không còn buổi phỏng vấn đang mở (IR-100) và buổi {@code COMPLETED} gần nhất
     * có đánh giá PASS.
     */
    boolean canOffer(Application application);

    /** Luật chuyển tay của NTD ({@link ApplicationStatus#employerTargets()}), bỏ OFFER khi chưa {@link #canOffer}. */
    Set<ApplicationStatus> employerTargets(Application application);

    /** Đóng đề nghị đang chờ khi đơn rời OFFER không qua {@link #change} (ứng viên rút hồ sơ). */
    void closePendingOffer(Application application, ApplicationStatus target, ApplicationActorType actorType,
                           String note);
}

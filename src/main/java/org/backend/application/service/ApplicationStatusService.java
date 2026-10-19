package org.backend.application.service;

import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationStatus;
import org.backend.user.entity.User;

public interface ApplicationStatusService {

    /**
     * Đổi trạng thái đơn và ghi lịch sử. Người gọi tự kiểm tra luật chuyển trạng thái của mình.
     * Chặn chuyển sang OFFER khi đơn còn buổi phỏng vấn đang mở; chuyển sang REJECTED thì kiểm tra mã lý do.
     *
     * @param note         lời nhắn từ chối (khi REJECTED) hoặc ghi chú lịch sử
     * @param publishEvent phát {@code ApplicationEvent(STATUS_CHANGED)} để gửi email cho ứng viên
     */
    Application change(Application application, ApplicationStatus target, ApplicationActorType actorType, User actor,
                       String reasonCode, String note, boolean shared, boolean publishEvent);
}

package org.backend.notification.inapp.service;

import org.backend.common.response.PageResponse;
import org.backend.notification.inapp.dto.request.NotificationFilterRequest;
import org.backend.notification.inapp.dto.response.NotificationResponse;
import org.backend.notification.inapp.enums.NotificationType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.function.Supplier;

public interface NotificationService {

    /**
     * Lưu thông báo vào hộp thư người nhận (transaction riêng) rồi đẩy SSE sau commit. {@code args} chạy trong
     * ngôn ngữ của người nhận nên có thể gọi {@code ErrorMessageLanguage.resolve} bên trong. Người gọi tự bắt lỗi:
     * thông báo hỏng không được làm hỏng nghiệp vụ.
     */
    void notify(Long recipientId, NotificationType type, Long targetId, String link, Supplier<Object[]> args);

    /** Mở kết nối SSE cho người đang đăng nhập; event đầu tiên là {@code connected} kèm số chưa đọc. */
    SseEmitter stream();

    PageResponse<NotificationResponse> search(NotificationFilterRequest request);

    long unreadCount();

    void markRead(Long id);

    void markAllRead();

    void delete(Long id);
}

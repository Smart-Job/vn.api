package org.backend.notification.inapp.dto.response;

import org.backend.notification.inapp.entity.Notification;
import org.backend.notification.inapp.enums.NotificationTargetType;
import org.backend.notification.inapp.enums.NotificationType;

import java.time.Instant;

/** Một dòng trong hộp thư; event SSE {@code notification} cũng mang đúng hình này. */
public record NotificationResponse(
        Long id,
        NotificationType type,
        NotificationTargetType targetType,
        Long targetId,
        String title,
        String content,
        String link,
        boolean read,
        Instant readAt,
        Instant createdAt) {

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getTargetType(),
                notification.getTargetId(), notification.getTitle(), notification.getContent(), notification.getLink(),
                notification.getReadAt() != null, notification.getReadAt(), notification.getCreatedAt());
    }
}

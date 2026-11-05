package org.backend.notification.inapp.dto.response;

import org.backend.notification.inapp.entity.Notification;
import org.backend.notification.inapp.enums.NotificationTargetType;
import org.backend.notification.inapp.enums.NotificationType;
import org.springframework.context.i18n.LocaleContextHolder;

import java.time.Instant;
import java.util.Locale;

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
        return from(notification, LocaleContextHolder.getLocale());
    }

    public static NotificationResponse from(Notification notification, Locale locale) {
        boolean english = locale != null && Locale.ENGLISH.getLanguage().equals(locale.getLanguage());
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getTargetType(),
                notification.getTargetId(), english && notification.getTitleEn() != null
                        ? notification.getTitleEn() : notification.getTitle(),
                english && notification.getContentEn() != null
                        ? notification.getContentEn() : notification.getContent(), notification.getLink(),
                notification.getReadAt() != null, notification.getReadAt(), notification.getCreatedAt());
    }
}

package org.backend.notification.inapp.realtime;

import org.junit.jupiter.api.Test;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NotificationStreamRegistryTest {

    @Test
    void notificationEventUsesEachStreamsLanguage() {
        NotificationStreamMessage message = new NotificationStreamMessage(7L,
                NotificationStreamMessage.EVENT_NOTIFICATION,
                Map.of("notificationVi", Map.of("title", "Tiếng Việt"),
                        "notificationEn", Map.of("title", "English"), "unreadCount", 2));

        assertEquals(Map.of("notification", Map.of("title", "Tiếng Việt"), "unreadCount", 2),
                NotificationStreamRegistry.dataForLocale(message, Locale.forLanguageTag("vi")));
        assertEquals(Map.of("notification", Map.of("title", "English"), "unreadCount", 2),
                NotificationStreamRegistry.dataForLocale(message, Locale.ENGLISH));
    }
}

package org.backend.notification.inapp;

import org.backend.common.config.WebConfig;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.i18n.LanguageContextFilter;
import org.backend.notification.inapp.controller.NotificationController;
import org.backend.notification.inapp.dto.response.NotificationResponse;
import org.backend.notification.inapp.entity.Notification;
import org.backend.notification.inapp.enums.NotificationType;
import org.backend.notification.inapp.realtime.NotificationRealtimePublisher;
import org.backend.notification.inapp.realtime.NotificationStreamRegistry;
import org.backend.notification.inapp.repository.NotificationRepository;
import org.backend.notification.inapp.service.NotificationService;
import org.backend.notification.inapp.service.impl.NotificationServiceImpl;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

class NotificationLocalizationTest {

    private Object previousResolver;

    @BeforeEach
    void setUp() {
        previousResolver = ReflectionTestUtils.getField(ErrorMessageLanguage.class, "instance");
        ErrorMessageLanguage messages = new ErrorMessageLanguage();
        ReflectionTestUtils.setField(messages, "vietnameseMessages", Map.of(
                "COMMON_SUCCESS", "Thành công",
                "NOTIFICATION_READ_SUCCESS", "Đã đánh dấu đã đọc",
                "NOTIFICATION_APPLICATION_STATUS_CHANGED_TITLE", "Trạng thái hồ sơ",
                "NOTIFICATION_APPLICATION_STATUS_CHANGED_CONTENT", "Hồ sơ {0} đã {2}",
                "STATUS_LABEL", "được duyệt"));
        ReflectionTestUtils.setField(messages, "englishMessages", Map.of(
                "COMMON_SUCCESS", "Success",
                "NOTIFICATION_READ_SUCCESS", "Marked as read",
                "NOTIFICATION_APPLICATION_STATUS_CHANGED_TITLE", "Application status",
                "NOTIFICATION_APPLICATION_STATUS_CHANGED_CONTENT", "Application {0} was {2}",
                "STATUS_LABEL", "approved"));
        ReflectionTestUtils.setField(ErrorMessageLanguage.class, "instance", messages);
    }

    @AfterEach
    void tearDown() {
        ReflectionTestUtils.setField(ErrorMessageLanguage.class, "instance", previousResolver);
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void responseMessageUsesRequestLocaleInsideSpringMvc() throws Exception {
        NotificationService service = mock(NotificationService.class);
        when(service.unreadCount()).thenReturn(2L);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationController(service))
                .setLocaleResolver(new WebConfig().localeResolver())
                .addFilters(new LanguageContextFilter())
                .build();

        mvc.perform(get("/api/v1/notifications/unread-count").header("Accept-Language", "en-US,en;q=0.9"))
                .andExpect(jsonPath("$.message").value("Success"));
        mvc.perform(get("/api/v1/notifications/unread-count").header("Accept-Language", "vi"))
                .andExpect(jsonPath("$.message").value("Thành công"));
        mvc.perform(get("/api/v1/notifications/unread-count"))
                .andExpect(jsonPath("$.message").value("Thành công"));
        mvc.perform(put("/api/v1/notifications/5/read").header("Accept-Language", "en"))
                .andExpect(jsonPath("$.message").value("Marked as read"));
        mvc.perform(put("/api/v1/notifications/5/read").header("Accept-Language", "vi"))
                .andExpect(jsonPath("$.message").value("Đã đánh dấu đã đọc"));
    }

    @Test
    void newNotificationKeepsBothTranslationsAndRestoresLocale() {
        NotificationRepository repository = mock(NotificationRepository.class);
        NotificationRealtimePublisher publisher = mock(NotificationRealtimePublisher.class);
        when(repository.save(any(Notification.class))).thenAnswer(call -> call.getArgument(0));
        when(repository.countByRecipientIdAndReadAtIsNull(7L)).thenReturn(1L);
        NotificationServiceImpl service = new NotificationServiceImpl(repository, mock(UserService.class),
                mock(NotificationStreamRegistry.class), publisher);
        LocaleContextHolder.setLocale(Locale.ENGLISH);

        service.notify(7L, NotificationType.APPLICATION_STATUS_CHANGED, 9L, "/applications/9",
                () -> new Object[]{"Engineer", "Acme", ErrorMessageLanguage.resolve("STATUS_LABEL")});

        org.mockito.ArgumentCaptor<Notification> saved = org.mockito.ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        Notification notification = saved.getValue();
        assertEquals("Trạng thái hồ sơ", notification.getTitle());
        assertEquals("Hồ sơ Engineer đã được duyệt", notification.getContent());
        assertEquals("Application status", notification.getTitleEn());
        assertEquals("Application Engineer was approved", notification.getContentEn());
        assertEquals("Application Engineer was approved", NotificationResponse.from(notification, Locale.ENGLISH).content());
        assertEquals("Hồ sơ Engineer đã được duyệt", NotificationResponse.from(notification, Locale.forLanguageTag("vi")).content());
        assertSame(Locale.ENGLISH, LocaleContextHolder.getLocale());
        verify(publisher).publishAfterCommit(eq(7L), eq("notification"), any());
    }

    @Test
    void oldNotificationFallsBackToStoredText() {
        Notification old = Notification.builder().title("Old title").content("Old content").build();
        assertEquals("Old title", NotificationResponse.from(old, Locale.ENGLISH).title());
        assertEquals("Old content", NotificationResponse.from(old, Locale.ENGLISH).content());
    }
}

package org.backend.notification.inapp.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.common.response.PageResponse;
import org.backend.notification.inapp.dto.request.NotificationFilterRequest;
import org.backend.notification.inapp.dto.response.NotificationResponse;
import org.backend.notification.inapp.entity.Notification;
import org.backend.notification.inapp.enums.NotificationType;
import org.backend.notification.inapp.realtime.NotificationRealtimePublisher;
import org.backend.notification.inapp.realtime.NotificationStreamMessage;
import org.backend.notification.inapp.realtime.NotificationStreamRegistry;
import org.backend.notification.inapp.repository.NotificationRepository;
import org.backend.notification.inapp.service.NotificationService;
import org.backend.user.enums.Language;
import org.backend.user.service.UserService;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final int TITLE_MAX_LENGTH = 255;
    private static final long RECONNECT_MILLIS = 3000;

    private final NotificationRepository notificationRepository;
    private final UserService userService;
    private final NotificationStreamRegistry registry;
    private final NotificationRealtimePublisher publisher;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notify(Long recipientId, NotificationType type, Long targetId, String link, Supplier<Object[]> args) {
        LocaleContext previous = LocaleContextHolder.getLocaleContext();
        Notification notification;
        try {
            RenderedText vietnamese = render(type, args, Language.VI);
            RenderedText english = render(type, args, Language.EN);
            notification = notificationRepository.save(Notification.builder()
                    .recipientId(recipientId)
                    .type(type)
                    .targetType(type.getTargetType())
                    .targetId(targetId)
                    .title(vietnamese.title())
                    .content(vietnamese.content())
                    .titleEn(english.title())
                    .contentEn(english.content())
                    .link(link)
                    .build());
        } finally {
            LocaleContextHolder.setLocaleContext(previous);
        }
        NotificationResponse vietnameseResponse = NotificationResponse.from(notification, Language.VI.toLocale());
        publisher.publishAfterCommit(recipientId, NotificationStreamMessage.EVENT_NOTIFICATION, Map.of(
                "notification", vietnameseResponse,
                "notificationVi", vietnameseResponse,
                "notificationEn", NotificationResponse.from(notification, Language.EN.toLocale()),
                "unreadCount", notificationRepository.countByRecipientIdAndReadAtIsNull(recipientId)));
    }

    private RenderedText render(NotificationType type, Supplier<Object[]> args, Language language) {
        LocaleContextHolder.setLocale(language.toLocale());
        Object[] values = Arrays.stream(args.get()).map(value -> value == null ? "" : value).toArray();
        String title = ErrorMessageLanguage.resolve(type.titleKey(), values);
        return new RenderedText(title.length() > TITLE_MAX_LENGTH ? title.substring(0, TITLE_MAX_LENGTH) : title,
                ErrorMessageLanguage.resolve(type.contentKey(), values));
    }

    private record RenderedText(String title, String content) {}

    @Override
    @Transactional(readOnly = true)
    public SseEmitter stream() {
        Long userId = currentUserId();
        SseEmitter emitter = registry.register(userId, LocaleContextHolder.getLocale());
        try {
            emitter.send(SseEmitter.event()
                    .name(NotificationStreamMessage.EVENT_CONNECTED)
                    .reconnectTime(RECONNECT_MILLIS)
                    .data(Map.of("unreadCount", notificationRepository.countByRecipientIdAndReadAtIsNull(userId))));
        } catch (IOException exception) {
            emitter.completeWithError(exception);
        }
        return emitter;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> search(NotificationFilterRequest request) {
        NotificationFilterRequest filter = request == null ? new NotificationFilterRequest() : request;
        filter.setRecipientId(currentUserId());
        return PageResponse.from(notificationRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(NotificationResponse::from));
    }

    @Override
    @Transactional(readOnly = true)
    public long unreadCount() {
        return notificationRepository.countByRecipientIdAndReadAtIsNull(currentUserId());
    }

    @Override
    @Transactional
    public void markRead(Long id) {
        Notification notification = owned(id);
        if (notification.getReadAt() != null) return;
        notification.setReadAt(Instant.now());
        notificationRepository.saveAndFlush(notification);
        publishUnreadCount(notification.getRecipientId());
    }

    @Override
    @Transactional
    public void markAllRead() {
        Long userId = currentUserId();
        if (notificationRepository.markAllRead(userId, Instant.now()) > 0) {
            publishUnreadCount(userId);
        }
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Notification notification = owned(id);
        notificationRepository.delete(notification);
        if (notification.getReadAt() == null) {
            notificationRepository.flush();
            publishUnreadCount(notification.getRecipientId());
        }
    }

    /** Cho các tab khác của cùng người cập nhật huy hiệu chuông. */
    private void publishUnreadCount(Long userId) {
        publisher.publishAfterCommit(userId, NotificationStreamMessage.EVENT_UNREAD_COUNT,
                Map.of("unreadCount", notificationRepository.countByRecipientIdAndReadAtIsNull(userId)));
    }

    private Notification owned(Long id) {
        return notificationRepository.findByIdAndRecipientId(id, currentUserId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.NOTIFICATION_NOT_FOUND));
    }

    private Long currentUserId() {
        return userService.getCurrentUserLogin().getId();
    }
}

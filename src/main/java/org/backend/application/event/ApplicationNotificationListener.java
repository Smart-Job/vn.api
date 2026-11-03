package org.backend.application.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.application.config.ApplicationProperties;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.notification.inapp.enums.NotificationType;
import org.backend.notification.inapp.service.NotificationService;
import org.backend.post.entity.EmployerPost;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;

/** Thông báo trong ứng dụng cho cùng các sự kiện mà {@link ApplicationEmailListener} gửi email. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplicationNotificationListener {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final ApplicationRepository applicationRepository;
    private final NotificationService notificationService;
    private final ApplicationProperties properties;
    private final ApplicationOfferRepository offerRepository;

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void handle(ApplicationEvent event) {
        Application application = applicationRepository.findWithPostById(event.applicationId()).orElse(null);
        if (application == null) return;
        EmployerPost post = application.getPost();
        Long candidateId = application.getCandidate().getId();
        Long employerId = post.getEmployer().getId();
        String postTitle = post.getTitle();
        String companyName = post.getCompany().getName();
        String candidateName = application.getFullName();
        String candidateUrl = properties.getCandidateUrl() + "/" + application.getId();
        String employerUrl = properties.getEmployerUrl() + "/" + application.getId();
        switch (event.action()) {
            case SUBMITTED -> {
                notify(candidateId, NotificationType.APPLICATION_SUBMITTED, application.getId(), candidateUrl,
                        () -> new Object[]{postTitle, companyName});
                notify(employerId, NotificationType.APPLICATION_NEW_CANDIDATE, application.getId(), employerUrl,
                        () -> new Object[]{candidateName, postTitle});
            }
            case STATUS_CHANGED -> {
                ApplicationStatus status = application.getStatus();
                if (!ApplicationEmailListener.NOTIFIED_STATUSES.contains(status)) return;
                notify(candidateId, NotificationType.APPLICATION_STATUS_CHANGED, application.getId(), candidateUrl,
                        () -> new Object[]{postTitle, companyName, ErrorMessageLanguage.resolve(status.labelKey())});
            }
            case WITHDRAWN -> notify(employerId, NotificationType.APPLICATION_WITHDRAWN, application.getId(),
                    employerUrl, () -> new Object[]{candidateName, postTitle});
            case OFFER_SENT -> offerRepository.findByApplication_Id(application.getId()).ifPresent(offer ->
                    notify(candidateId, NotificationType.OFFER_SENT, application.getId(), candidateUrl,
                            () -> new Object[]{offer.getPosition(), companyName, ErrorMessageLanguage.resolve(
                                    "INTERVIEW_EMAIL_TIME", TIME.format(offer.getExpiresAt()))}));
            case OFFER_ACCEPTED -> notify(employerId, NotificationType.OFFER_ACCEPTED, application.getId(),
                    employerUrl, () -> new Object[]{candidateName, postTitle});
            case OFFER_DECLINED -> notify(employerId, NotificationType.OFFER_DECLINED, application.getId(),
                    employerUrl, () -> new Object[]{candidateName, postTitle});
            default -> {
            }
        }
    }

    private void notify(Long recipientId, NotificationType type, Long targetId, String link, Supplier<Object[]> args) {
        try {
            notificationService.notify(recipientId, type, targetId, link, args);
        } catch (RuntimeException exception) {
            log.error("Cannot create notification {} for user {}", type, recipientId, exception);
        }
    }
}

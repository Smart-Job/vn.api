package org.backend.interview.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.repository.InterviewRepository;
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
import java.util.Map;
import java.util.function.Supplier;

/** Thông báo trong ứng dụng cho cùng các sự kiện mà {@link InterviewEmailListener} gửi email. */
@Slf4j
@Component
@RequiredArgsConstructor
public class InterviewNotificationListener {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    /** Sự kiện báo cho ứng viên; các sự kiện còn lại trong {@link #EMPLOYER} báo cho nhà tuyển dụng. */
    private static final Map<InterviewAction, NotificationType> CANDIDATE = Map.of(
            InterviewAction.INVITED, NotificationType.INTERVIEW_INVITED,
            InterviewAction.RESCHEDULED, NotificationType.INTERVIEW_RESCHEDULED,
            InterviewAction.UPDATED, NotificationType.INTERVIEW_UPDATED,
            InterviewAction.RESCHEDULE_ACCEPTED, NotificationType.INTERVIEW_RESCHEDULE_ACCEPTED,
            InterviewAction.RESCHEDULE_REJECTED, NotificationType.INTERVIEW_RESCHEDULE_REJECTED,
            InterviewAction.CANCELLED, NotificationType.INTERVIEW_CANCELLED);
    private static final Map<InterviewAction, NotificationType> EMPLOYER = Map.of(
            InterviewAction.CONFIRMED, NotificationType.INTERVIEW_CONFIRMED,
            InterviewAction.DECLINED, NotificationType.INTERVIEW_DECLINED,
            InterviewAction.RESCHEDULE_REQUESTED, NotificationType.INTERVIEW_RESCHEDULE_REQUESTED);

    private final InterviewRepository interviewRepository;
    private final NotificationService notificationService;
    private final InterviewProperties properties;

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void handle(InterviewEvent event) {
        NotificationType candidateType = CANDIDATE.get(event.action());
        NotificationType employerType = EMPLOYER.get(event.action());
        if (candidateType == null && employerType == null) return;
        Interview interview = interviewRepository.findWithDetailsById(event.interviewId()).orElse(null);
        if (interview == null) return;
        EmployerPost post = interview.getApplication().getPost();
        String postTitle = post.getTitle();
        String time = TIME.format(interview.getScheduledAt());
        if (candidateType != null) {
            String companyName = post.getCompany().getName();
            notify(interview.getCandidate().getId(), candidateType, interview.getId(), candidateUrl(interview),
                    () -> new Object[]{postTitle, companyName, time(time)});
        } else {
            String candidateName = interview.getApplication().getFullName();
            notify(interview.getEmployer().getId(), employerType, interview.getId(), employerUrl(interview),
                    () -> new Object[]{candidateName, postTitle, time(time)});
        }
    }

    /** IR-92: nhắc lịch cho cả hai bên, job gọi cạnh {@link InterviewEmailListener#sendReminder(Long)}. */
    @Transactional(readOnly = true)
    public void sendReminder(Long interviewId) {
        Interview interview = interviewRepository.findWithDetailsById(interviewId).orElse(null);
        if (interview == null || !interview.getStatus().canJoin()) return;
        EmployerPost post = interview.getApplication().getPost();
        String postTitle = post.getTitle();
        String companyName = post.getCompany().getName();
        String candidateName = interview.getApplication().getFullName();
        String time = TIME.format(interview.getScheduledAt());
        notify(interview.getCandidate().getId(), NotificationType.INTERVIEW_REMINDER, interview.getId(),
                candidateUrl(interview), () -> new Object[]{postTitle, companyName, time(time)});
        notify(interview.getEmployer().getId(), NotificationType.INTERVIEW_REMINDER, interview.getId(),
                employerUrl(interview), () -> new Object[]{postTitle, candidateName, time(time)});
    }

    private String candidateUrl(Interview interview) {
        return properties.getCandidateUrl() + "/" + interview.getId();
    }

    private String employerUrl(Interview interview) {
        return properties.getEmployerUrl() + "/" + interview.getId();
    }

    /** Gọi trong supplier để "(giờ Việt Nam)" theo ngôn ngữ người nhận. */
    private static String time(String formatted) {
        return ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_TIME", formatted);
    }

    private void notify(Long recipientId, NotificationType type, Long targetId, String link, Supplier<Object[]> args) {
        try {
            notificationService.notify(recipientId, type, targetId, link, args);
        } catch (RuntimeException exception) {
            log.error("Cannot create notification {} for user {}", type, recipientId, exception);
        }
    }
}

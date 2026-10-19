package org.backend.interview.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.address.service.AddressService;
import org.backend.application.entity.Application;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.repository.InterviewRescheduleRequestRepository;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.backend.notification.email.service.EmailService;
import org.backend.post.entity.EmployerPost;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.enums.Language;
import org.backend.user.repository.UserSettingRepository;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Email phỏng vấn, gửi theo ngôn ngữ của từng người nhận. Không bao giờ chứa token VideoSDK.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InterviewEmailListener {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final InterviewRepository interviewRepository;
    private final InterviewRescheduleRequestRepository requestRepository;
    private final UserSettingRepository userSettingRepository;
    private final EmailService emailService;
    private final InterviewProperties properties;
    private final AddressService addressService;

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void handle(InterviewEvent event) {
        if (event.action() == InterviewAction.ENDED) return;
        Interview interview = interviewRepository.findWithDetailsById(event.interviewId()).orElse(null);
        if (interview == null) return;
        User candidate = interview.getCandidate();
        User employer = interview.getEmployer();
        switch (event.action()) {
            case INVITED -> send(candidate, EmailTemplateCode.INTERVIEW_INVITED, () -> invitation(interview));
            case RESCHEDULED -> send(candidate, EmailTemplateCode.INTERVIEW_RESCHEDULED, () -> invitation(interview));
            case UPDATED -> send(candidate, EmailTemplateCode.INTERVIEW_UPDATED, () -> invitation(interview));
            case CONFIRMED -> send(employer, EmailTemplateCode.INTERVIEW_CONFIRMED, () -> employerBase(interview));
            case DECLINED -> send(employer, EmailTemplateCode.INTERVIEW_DECLINED, () -> {
                Map<String, String> variables = employerBase(interview);
                variables.put("reason", text(interview.getDeclineReason()));
                variables.put("afterConfirm", ErrorMessageLanguage.resolve(interview.isDeclinedAfterConfirm()
                        ? "INTERVIEW_EMAIL_DECLINED_AFTER_CONFIRM" : "INTERVIEW_EMAIL_DECLINED_BEFORE_CONFIRM"));
                return variables;
            });
            case RESCHEDULE_REQUESTED -> send(employer, EmailTemplateCode.INTERVIEW_RESCHEDULE_REQUESTED, () -> {
                InterviewRescheduleRequest request = latestRequest(interview, RescheduleRequestStatus.PENDING);
                Map<String, String> variables = employerBase(interview);
                variables.put("currentTime", time(request == null ? interview.getScheduledAt() : request.getOriginalScheduledAt()));
                variables.put("proposedTimes", request == null ? "" : request.getProposedTimes().stream()
                        .map(this::time).collect(Collectors.joining("; ")));
                variables.put("reason", request == null ? "" : text(request.getReason()));
                return variables;
            });
            case RESCHEDULE_ACCEPTED -> send(candidate, EmailTemplateCode.INTERVIEW_RESCHEDULE_ACCEPTED,
                    () -> invitation(interview));
            case RESCHEDULE_REJECTED -> send(candidate, EmailTemplateCode.INTERVIEW_RESCHEDULE_REJECTED, () -> {
                InterviewRescheduleRequest request = latestRequest(interview, RescheduleRequestStatus.REJECTED);
                Map<String, String> variables = candidateBase(interview);
                variables.put("note", request == null || request.getResponseNote() == null ? ""
                        : ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_EMPLOYER_NOTE", request.getResponseNote()));
                return variables;
            });
            case CANCELLED -> send(candidate, EmailTemplateCode.INTERVIEW_CANCELLED, () -> {
                Map<String, String> variables = candidateBase(interview);
                variables.put("reason", text(interview.getCancelReason()));
                return variables;
            });
            default -> {
            }
        }
    }

    /**
     * IR-92: nhắc lịch cho cả hai bên. Job gọi trực tiếp vì job không chạy trong transaction nên không dùng
     * được {@code @TransactionalEventListener}.
     */
    @Transactional(readOnly = true)
    public void sendReminder(Long interviewId) {
        Interview interview = interviewRepository.findWithDetailsById(interviewId).orElse(null);
        if (interview == null || !interview.getStatus().canJoin()) return;
        send(interview.getCandidate(), EmailTemplateCode.INTERVIEW_REMINDER_CANDIDATE, () -> {
            Map<String, String> variables = invitation(interview);
            variables.put("notConfirmed", interview.getStatus() == InterviewStatus.SCHEDULED
                    ? ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_NOT_CONFIRMED") : "");
            return variables;
        });
        send(interview.getEmployer(), EmailTemplateCode.INTERVIEW_REMINDER_EMPLOYER, () -> {
            Map<String, String> variables = employerBase(interview);
            variables.put("formatBlock", formatBlock(interview));
            variables.put("status", ErrorMessageLanguage.resolve(interview.getStatus().labelKey()));
            return variables;
        });
    }

    /** Biến cho email mời / dời lịch / cập nhật / chọn giờ đề xuất / nhắc lịch gửi ứng viên. */
    private Map<String, String> invitation(Interview interview) {
        Map<String, String> variables = candidateBase(interview);
        variables.put("roundNo", String.valueOf(interview.getRoundNo()));
        variables.put("roundTitle", interview.getRoundTitle() == null
                ? ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_ROUND", String.valueOf(interview.getRoundNo()))
                : ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_ROUND_TITLE", String.valueOf(interview.getRoundNo()),
                interview.getRoundTitle()));
        variables.put("duration", ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_DURATION",
                String.valueOf(interview.getDurationMinutes())));
        variables.put("formatBlock", formatBlock(interview));
        variables.put("note", interview.getNoteForCandidate() == null ? ""
                : ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_EMPLOYER_NOTE", interview.getNoteForCandidate()));
        return variables;
    }

    private Map<String, String> candidateBase(Interview interview) {
        Application application = interview.getApplication();
        EmployerPost post = application.getPost();
        Map<String, String> variables = new HashMap<>();
        variables.put("fullName", interview.getCandidate().getFullName());
        variables.put("postTitle", post.getTitle());
        variables.put("companyName", post.getCompany().getName());
        variables.put("time", time(interview.getScheduledAt()));
        variables.put("interviewUrl", properties.getCandidateUrl() + "/" + interview.getId());
        return variables;
    }

    private Map<String, String> employerBase(Interview interview) {
        Map<String, String> variables = new HashMap<>();
        variables.put("employerName", interview.getEmployer().getFullName());
        variables.put("candidateName", interview.getApplication().getFullName());
        variables.put("postTitle", interview.getApplication().getPost().getTitle());
        variables.put("time", time(interview.getScheduledAt()));
        variables.put("interviewUrl", properties.getEmployerUrl() + "/" + interview.getId());
        return variables;
    }

    /** ONSITE: địa điểm + người liên hệ; ONLINE: hướng dẫn nút "Vào phòng". */
    private String formatBlock(Interview interview) {
        if (interview.getType() == InterviewType.ONLINE) {
            return ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_FORMAT_ONLINE",
                    String.valueOf(properties.getJoinEarlyMinutes()));
        }
        String location = ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_LOCATION",
                text(addressService.format(interview.getAddress())));
        return interview.getContactInfo() == null ? location
                : location + " - " + ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_CONTACT", interview.getContactInfo());
    }

    private InterviewRescheduleRequest latestRequest(Interview interview, RescheduleRequestStatus status) {
        return requestRepository.findByInterview_IdOrderByCreatedAtAscIdAsc(interview.getId()).stream()
                .filter(request -> request.getStatus() == status)
                .max(Comparator.comparing(InterviewRescheduleRequest::getId)).orElse(null);
    }

    private String time(Instant instant) {
        return ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_TIME", TIME.format(instant));
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private void send(User recipient, EmailTemplateCode code, Supplier<Map<String, String>> variables) {
        Locale previous = LocaleContextHolder.getLocale();
        LocaleContextHolder.setLocale(userSettingRepository.findByUserId(recipient.getId())
                .map(UserSetting::getLanguage).orElse(Language.VI).toLocale());
        try {
            Map<String, String> escaped = new HashMap<>();
            variables.get().forEach((key, value) ->
                    escaped.put(key, HtmlUtils.htmlEscape(value == null ? "" : value, StandardCharsets.UTF_8.name())));
            emailService.sendTemplateEmail(recipient.getEmail(), code, escaped);
        } catch (RuntimeException exception) {
            log.error("Cannot send interview email {} to user {}", code, recipient.getId(), exception);
        } finally {
            LocaleContextHolder.setLocale(previous);
        }
    }
}

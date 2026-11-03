package org.backend.application.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.application.config.ApplicationProperties;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationOffer;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.common.i18n.ErrorMessageLanguage;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.repository.LookupValueRepository;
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
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

@Slf4j
@Component
@RequiredArgsConstructor
public class ApplicationEmailListener {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    private static final DateTimeFormatter START_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    static final Set<ApplicationStatus> NOTIFIED_STATUSES = Set.of(ApplicationStatus.REVIEWING,
            ApplicationStatus.INTERVIEW, ApplicationStatus.OFFER, ApplicationStatus.HIRED, ApplicationStatus.REJECTED);

    private final ApplicationRepository applicationRepository;
    private final UserSettingRepository userSettingRepository;
    private final LookupValueRepository lookupValueRepository;
    private final EmailService emailService;
    private final ApplicationProperties properties;
    private final ApplicationOfferRepository offerRepository;

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void handle(ApplicationEvent event) {
        Application application = applicationRepository.findWithPostById(event.applicationId()).orElse(null);
        if (application == null) return;
        EmployerPost post = application.getPost();
        User candidate = application.getCandidate();
        User employer = post.getEmployer();
        String candidateUrl = properties.getCandidateUrl() + "/" + application.getId();
        String employerUrl = properties.getEmployerUrl() + "/" + application.getId();
        switch (event.action()) {
            case SUBMITTED -> {
                send(candidate, EmailTemplateCode.APPLICATION_SUBMITTED, () -> Map.of(
                        "fullName", candidate.getFullName(), "postTitle", post.getTitle(),
                        "companyName", post.getCompany().getName(), "applicationUrl", candidateUrl));
                if (post.isReceiveNotifyNewApplication()) {
                    send(employer, EmailTemplateCode.APPLICATION_NEW_CANDIDATE, () -> Map.of(
                            "employerName", employer.getFullName(), "candidateName", application.getFullName(),
                            "postTitle", post.getTitle(), "applicationUrl", employerUrl));
                }
            }
            case STATUS_CHANGED -> {
                if (!NOTIFIED_STATUSES.contains(application.getStatus())) return;
                send(candidate, EmailTemplateCode.APPLICATION_STATUS_CHANGED, () -> Map.of(
                        "fullName", candidate.getFullName(), "postTitle", post.getTitle(),
                        "companyName", post.getCompany().getName(), "applicationUrl", candidateUrl,
                        "statusLabel", ErrorMessageLanguage.resolve(application.getStatus().labelKey()),
                        "message", rejectionMessage(application)));
            }
            case WITHDRAWN -> send(employer, EmailTemplateCode.APPLICATION_WITHDRAWN, () -> Map.of(
                    "employerName", employer.getFullName(), "candidateName", application.getFullName(),
                    "postTitle", post.getTitle(), "applicationUrl", employerUrl,
                    "withdrawReason", application.getWithdrawReason() == null ? "" : application.getWithdrawReason()));
            case OFFER_SENT, OFFER_ACCEPTED, OFFER_DECLINED -> offerRepository.findByApplication_Id(application.getId())
                    .ifPresent(offer -> sendOffer(event.action(), application, offer, candidateUrl, employerUrl));
            default -> {
            }
        }
    }

    private void sendOffer(ApplicationHistoryAction action, Application application, ApplicationOffer offer,
                           String candidateUrl, String employerUrl) {
        EmployerPost post = application.getPost();
        User employer = post.getEmployer();
        switch (action) {
            case OFFER_SENT -> send(application.getCandidate(), EmailTemplateCode.OFFER_SENT, () -> Map.of(
                    "fullName", application.getCandidate().getFullName(), "companyName", post.getCompany().getName(),
                    "postTitle", post.getTitle(), "position", offer.getPosition(),
                    "salary", formatSalary(offer.getSalary()), "startDate", offer.getStartDate().format(START_DATE),
                    "note", offer.getNote() == null ? "" : offer.getNote(),
                    "expiresAt", ErrorMessageLanguage.resolve("INTERVIEW_EMAIL_TIME", TIME.format(offer.getExpiresAt())),
                    "applicationUrl", candidateUrl));
            case OFFER_ACCEPTED -> send(employer, EmailTemplateCode.OFFER_ACCEPTED, () -> Map.of(
                    "employerName", employer.getFullName(), "candidateName", application.getFullName(),
                    "postTitle", post.getTitle(), "position", offer.getPosition(), "applicationUrl", employerUrl));
            default -> send(employer, EmailTemplateCode.OFFER_DECLINED, () -> Map.of(
                    "employerName", employer.getFullName(), "candidateName", application.getFullName(),
                    "postTitle", post.getTitle(), "position", offer.getPosition(), "applicationUrl", employerUrl,
                    "declineReason", offer.getDeclineReason() == null ? ""
                            : ErrorMessageLanguage.resolve("APPLICATION_EMAIL_REJECTION_REASON", offer.getDeclineReason())));
        }
    }

    static String formatSalary(Long salary) {
        return String.format(Locale.ROOT, "%,d VND", salary).replace(',', '.');
    }

    private void send(User recipient, EmailTemplateCode code, Supplier<Map<String, String>> variables) {
        Locale previous = LocaleContextHolder.getLocale();
        LocaleContextHolder.setLocale(userSettingRepository.findByUserId(recipient.getId())
                .map(UserSetting::getLanguage).orElse(Language.VI).toLocale());
        try {
            Map<String, String> escaped = new HashMap<>();
            variables.get().forEach((key, value) ->
                    escaped.put(key, HtmlUtils.htmlEscape(value, StandardCharsets.UTF_8.name())));
            emailService.sendTemplateEmail(recipient.getEmail(), code, escaped);
        } catch (RuntimeException exception) {
            log.error("Cannot send application email {} to user {}", code, recipient.getId(), exception);
        } finally {
            LocaleContextHolder.setLocale(previous);
        }
    }

    private String rejectionMessage(Application application) {
        if (application.getStatus() != ApplicationStatus.REJECTED) return "";
        String message = "";
        if (application.isRejectionShared()) {
            String reason = lookupValueRepository.findByTypeAndCodeIn(
                            LookupTypes.APPLICATION_REJECTION_REASON, List.of(application.getRejectionReasonCode()))
                    .stream().findFirst().map(value -> LookupValueResponse.from(value).getName())
                    .orElse(application.getRejectionReasonCode());
            message = ErrorMessageLanguage.resolve("APPLICATION_EMAIL_REJECTION_REASON", reason)
                    + (application.getRejectionNote() == null ? "" : " - " + application.getRejectionNote()) + ". ";
        }
        return message + ErrorMessageLanguage.resolve("APPLICATION_EMAIL_REAPPLY_FROM", DATE.format(
                application.getStatusChangedAt().plus(properties.getReapplyCooldownDays(), ChronoUnit.DAYS)));
    }
}

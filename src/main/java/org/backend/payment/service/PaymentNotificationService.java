package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.application.repository.ApplicationRepository;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.interview.entity.Interview;
import org.backend.interview.repository.InterviewRepository;
import org.backend.notification.email.enums.EmailTemplateCode;
import org.backend.notification.email.service.EmailService;
import org.backend.notification.inapp.enums.NotificationType;
import org.backend.notification.inapp.service.NotificationService;
import org.backend.payment.config.PaymentClockConfig;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.dto.response.PostStatsResponse;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.event.CallMinutesShortfallEvent;
import org.backend.payment.event.PaymentSucceededEvent;
import org.backend.payment.repository.PaymentOrderRepository;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.user.entity.User;
import org.backend.user.entity.UserSetting;
import org.backend.user.enums.Language;
import org.backend.user.repository.UserSettingRepository;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Email và thông báo trong ứng dụng của gói VIP: kích hoạt gói, gói sắp hết hạn / đã hết hạn, tin sắp hết thời hạn hiển thị, hết nổi bật, buổi gọi
 * vượt hạn mức phút. Gửi sau commit; mỗi email nhắc hạn giành quyền gửi bằng UPDATE có điều kiện nên không gửi trùng.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentNotificationService {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(PaymentClockConfig.VIETNAM);
    private static final int BATCH = 100;

    private final PaymentOrderRepository orderRepository;
    private final CompanySubscriptionRepository subscriptionRepository;
    private final CompanyRepository companyRepository;
    private final EmployerPostRepository postRepository;
    private final InterviewRepository interviewRepository;
    private final ApplicationRepository applicationRepository;
    private final UserSettingRepository userSettingRepository;
    private final EmailService emailService;
    private final NotificationService notificationService;
    private final PostStatsService postStatsService;
    private final PaymentProperties properties;
    private final Clock clock;

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onPaymentSucceeded(PaymentSucceededEvent event) {
        PaymentOrder order = orderRepository.findById(event.orderId()).orElse(null);
        if (order == null || order.getSubscriptionId() == null) return;
        CompanySubscription subscription = subscriptionRepository.findById(order.getSubscriptionId()).orElse(null);
        User owner = owner(order.getCompanyId());
        if (subscription == null || owner == null) return;
        send(owner, EmailTemplateCode.SUBSCRIPTION_ACTIVATED, () -> {
            Map<String, String> variables = base(owner);
            variables.put("orderCode", order.getCode());
            variables.put("planName", subscription.getPlanName());
            variables.put("paidAt", order.getPaidAt() == null ? "" : TIME.format(order.getPaidAt()));
            variables.put("amount", money(order.getAmountVnd()));
            variables.put("endsAt", TIME.format(subscription.getEndsAt()));
            variables.put("benefits", benefits(subscription));
            variables.put("subscriptionUrl", properties.getSubscriptionUrl());
            return variables;
        });
        String endsAt = TIME.format(subscription.getEndsAt());
        notify(owner, NotificationType.SUBSCRIPTION_ACTIVATED, subscription.getId(), properties.getSubscriptionUrl(),
                subscription.getPlanName(), endsAt);
    }

    @Async
    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onShortfall(CallMinutesShortfallEvent event) {
        Interview interview = interviewRepository.findWithDetailsById(event.interviewId()).orElse(null);
        if (interview == null) return;
        User employer = interview.getEmployer();
        send(employer, EmailTemplateCode.CALL_MINUTES_SHORTFALL, () -> {
            Map<String, String> variables = base(employer);
            variables.put("candidateName", interview.getApplication().getFullName());
            variables.put("postTitle", interview.getApplication().getPost().getTitle());
            variables.put("billedMinutes", String.valueOf(event.billedMinutes()));
            variables.put("shortfall", String.valueOf(event.shortfallMinutes()));
            variables.put("subscriptionUrl", properties.getSubscriptionUrl());
            return variables;
        });
        notify(employer, NotificationType.CALL_MINUTES_SHORTFALL, null, properties.getSubscriptionUrl(),
                interview.getApplication().getFullName(), String.valueOf(event.shortfallMinutes()));
    }

    /** Job: email cho các đăng ký vừa chuyển EXPIRED. */
    public void sendSubscriptionExpired(List<Long> subscriptionIds) {
        for (Long id : subscriptionIds) {
            CompanySubscription subscription = subscriptionRepository.findById(id).orElse(null);
            User owner = subscription == null ? null : owner(subscription.getCompanyId());
            if (owner == null) continue;
            send(owner, EmailTemplateCode.SUBSCRIPTION_EXPIRED, () -> subscriptionVariables(owner, subscription));
            notify(owner, NotificationType.SUBSCRIPTION_EXPIRED, id, properties.getSubscriptionUrl(),
                    subscription.getPlanName());
        }
    }

    /** Job: gói sắp hết hạn, tin sắp hết thời hạn hiển thị và tin vừa hết nổi bật. */
    public void sendDueNotifications() {
        Instant now = clock.instant();
        List<Long> expiringSubscriptions = subscriptionRepository.findExpiringSoon(now,
                now.plus(properties.getSubscriptionExpiringNoticeDays(), ChronoUnit.DAYS), PageRequest.of(0, BATCH));
        for (Long id : expiringSubscriptions) {
            if (subscriptionRepository.claimExpiringNotice(id, now) != 1) continue;
            CompanySubscription subscription = subscriptionRepository.findById(id).orElse(null);
            User owner = subscription == null ? null : owner(subscription.getCompanyId());
            if (owner != null) {
                send(owner, EmailTemplateCode.SUBSCRIPTION_EXPIRING, () -> subscriptionVariables(owner, subscription));
                notify(owner, NotificationType.SUBSCRIPTION_EXPIRING, id, properties.getSubscriptionUrl(),
                        subscription.getPlanName(), TIME.format(subscription.getEndsAt()));
            }
        }
        List<Long> expiring = postRepository.findIdsDueExpiringNotice(now,
                now.plus(properties.getPostExpiringNoticeDays(), ChronoUnit.DAYS), PageRequest.of(0, BATCH));
        for (Long postId : expiring) {
            if (postRepository.claimExpiringNotice(postId, now) == 1) sendPostExpiring(postId);
        }
        List<Long> featuredEnded = postRepository.findIdsDueFeaturedEndedNotice(now, now.minus(2, ChronoUnit.DAYS),
                PageRequest.of(0, BATCH));
        for (Long postId : featuredEnded) {
            if (postRepository.claimFeaturedEndedNotice(postId, now) == 1) sendFeaturedEnded(postId);
        }
    }

    private void sendPostExpiring(Long postId) {
        EmployerPost post = postRepository.findById(postId).orElse(null);
        if (post == null || post.getEmployer() == null) return;
        long applications = applicationRepository.countByPost_Id(postId);
        User employer = post.getEmployer();
        send(employer, EmailTemplateCode.POST_EXPIRING, () -> {
            Map<String, String> variables = base(employer);
            variables.put("postTitle", post.getTitle());
            variables.put("paidUntil", post.getPaidUntil() == null ? "" : TIME.format(post.getPaidUntil()));
            variables.put("applications", String.valueOf(applications));
            variables.put("postUrl", postUrl(postId));
            return variables;
        });
        notify(employer, NotificationType.POST_EXPIRING, postId, postUrl(postId), post.getTitle(),
                post.getPaidUntil() == null ? "" : TIME.format(post.getPaidUntil()));
    }

    private void sendFeaturedEnded(Long postId) {
        EmployerPost post = postRepository.findById(postId).orElse(null);
        if (post == null || post.getEmployer() == null) return;
        PostStatsResponse stats = postStatsService.compute(post);
        User employer = post.getEmployer();
        send(employer, EmailTemplateCode.FEATURED_ENDED, () -> {
            Map<String, String> variables = base(employer);
            variables.put("postTitle", post.getTitle());
            variables.put("featuredViews", stats.getFeaturedAverage() == null ? "0" : String.valueOf(stats.getFeaturedAverage().detailViews()));
            variables.put("featuredApplications", stats.getFeaturedAverage() == null ? "0" : String.valueOf(stats.getFeaturedAverage().applications()));
            variables.put("normalViews", stats.getNormalAverage() == null ? "0" : String.valueOf(stats.getNormalAverage().detailViews()));
            variables.put("normalApplications", stats.getNormalAverage() == null ? "0" : String.valueOf(stats.getNormalAverage().applications()));
            variables.put("postUrl", postUrl(postId));
            return variables;
        });
        notify(employer, NotificationType.FEATURED_ENDED, postId, postUrl(postId), post.getTitle());
    }

    private Map<String, String> subscriptionVariables(User owner, CompanySubscription subscription) {
        Map<String, String> variables = base(owner);
        variables.put("planName", subscription.getPlanName());
        variables.put("endsAt", TIME.format(subscription.getEndsAt()));
        variables.put("subscriptionUrl", properties.getSubscriptionUrl());
        return variables;
    }

    /** "20 tin đăng mới / tháng, 3 lượt nổi bật / tháng, 300 phút phỏng vấn online / tháng, tin hiển thị 30 ngày". */
    private static String benefits(CompanySubscription s) {
        return quota(s.getPostQuota(), "tin đăng mới") + ", " + quota(s.getFeaturedQuota(), "lượt nổi bật") + ", "
                + quota(s.getInterviewMinutes(), "phút phỏng vấn online") + ", tin hiển thị " + s.getPostVisibleDays() + " ngày";
    }

    private static String quota(Integer limit, String label) {
        return (limit == null ? "không giới hạn " : limit + " ") + label + " / tháng";
    }

    private User owner(Long companyId) {
        return companyRepository.findWithOwnerAndAddressById(companyId).map(Company::getOwner).orElse(null);
    }

    private String postUrl(Long postId) {
        return properties.getPostUrl().replace("{id}", String.valueOf(postId));
    }

    private static Map<String, String> base(User user) {
        Map<String, String> variables = new HashMap<>();
        variables.put("fullName", user.getFullName());
        return variables;
    }

    private static String money(Long amount) {
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount == null ? 0 : amount);
    }

    private void notify(User recipient, NotificationType type, Long targetId, String link, Object... args) {
        try {
            notificationService.notify(recipient.getId(), type, targetId, link, () -> args);
        } catch (RuntimeException exception) {
            log.error("Cannot create payment notification {} for user {}", type, recipient.getId(), exception);
        }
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
            log.error("Cannot send payment email {} to user {}", code, recipient.getId(), exception);
        } finally {
            LocaleContextHolder.setLocale(previous);
        }
    }
}

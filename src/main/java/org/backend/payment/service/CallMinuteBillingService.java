package org.backend.payment.service;

import lombok.extern.slf4j.Slf4j;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.service.InterviewCallService;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.entity.InterviewCallBilling;
import org.backend.payment.enums.CallBillingStatus;
import org.backend.payment.enums.SubscriptionFeature;
import org.backend.payment.enums.UsageRefType;
import org.backend.payment.repository.InterviewCallBillingRepository;
import org.backend.payment.event.CallMinutesShortfallEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;

/**
 * Phút gọi của buổi phỏng vấn ONLINE (vip-subscription-design.md §3.5): giữ {@code durationMinutes} khi đặt lịch, quyết
 * toán theo {@code interviews.call_duration_seconds} sau khi phòng đóng và ghi lượt dùng phút vào hạn mức gói.
 * Thứ tự khóa: company → billing.
 */
@Slf4j
@Service
public class CallMinuteBillingService {
    private static final int SETTLE_BATCH = 50;

    private final InterviewCallBillingRepository billingRepository;
    private final InterviewRepository interviewRepository;
    private final InterviewCallService callService;
    private final InterviewProperties interviewProperties;
    private final SubscriptionService subscriptionService;
    private final PaymentProperties properties;
    private final Clock clock;
    private final TransactionTemplate transaction;
    private final ApplicationEventPublisher events;

    public CallMinuteBillingService(InterviewCallBillingRepository billingRepository, InterviewRepository interviewRepository,
                                    @Lazy InterviewCallService callService, InterviewProperties interviewProperties,
                                    SubscriptionService subscriptionService, PaymentProperties properties, Clock clock,
                                    PlatformTransactionManager transactionManager, ApplicationEventPublisher events) {
        this.billingRepository = billingRepository;
        this.interviewRepository = interviewRepository;
        this.callService = callService;
        this.interviewProperties = interviewProperties;
        this.subscriptionService = subscriptionService;
        this.properties = properties;
        this.clock = clock;
        this.transaction = new TransactionTemplate(transactionManager);
        this.events = events;
    }

    /**
     * Gọi sau khi tạo / sửa buổi (trong transaction của module interview). Buổi ONLINE đang mở giữ đúng
     * {@code durationMinutes}; buổi chuyển sang ONSITE thì nhả (hoặc chờ quyết toán nếu đã có phiên gọi). Không đủ phút
     * trong chu kỳ → 400 {@code SUBSCRIPTION_QUOTA_EXCEEDED} và cả thao tác rollback.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void syncReservation(Interview interview) {
        Long companyId = interview.getApplication().getPost().getCompany().getId();
        boolean online = interview.getType() == InterviewType.ONLINE && interview.getStatus().isOpen();
        if (!online && billingRepository.findByInterviewId(interview.getId()).isEmpty()) return;
        EffectivePlan plan = subscriptionService.lockEffective(companyId);
        InterviewCallBilling billing = billingRepository.findByInterviewIdForUpdate(interview.getId()).orElse(null);
        if (billing == null) {
            if (!online) return;
            billing = billingRepository.saveAndFlush(InterviewCallBilling.builder().interviewId(interview.getId())
                    .companyId(companyId).status(CallBillingStatus.RESERVED).build());
        }
        if (online) {
            // Dời lịch sau khi đã quyết toán: mở lại, các số đã trừ giữ nguyên (cộng dồn).
            billing.setStatus(CallBillingStatus.RESERVED);
            int target = interview.getDurationMinutes();
            int extra = target - billing.getReservedMinutes();
            Long available = subscriptionService.availableMinutes(companyId, plan);
            if (extra > 0 && available != null && extra > available) {
                throw subscriptionService.quotaExceeded(plan, SubscriptionFeature.INTERVIEW_MINUTES,
                        plan.interviewMinutes() - available);
            }
            billing.setReservedMinutes(target);
        } else if (billing.getStatus() == CallBillingStatus.RESERVED || billing.getStatus() == CallBillingStatus.PENDING_SETTLEMENT) {
            if (interview.getCallDurationSeconds() > billing.getBilledSeconds() || hasOpenRoom(interview)) {
                billing.setStatus(CallBillingStatus.PENDING_SETTLEMENT);
            } else {
                billing.setReservedMinutes(0);
                billing.setStatus(billing.getChargedMinutes() > 0 ? CallBillingStatus.SETTLED : CallBillingStatus.RELEASED);
            }
        }
        billingRepository.saveAndFlush(billing);
    }

    /** Buổi vừa kết thúc (hoàn thành / vắng / huỷ / từ chối): chuyển sang chờ quyết toán. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void markEnded(Long interviewId) {
        billingRepository.findByInterviewIdForUpdate(interviewId).ifPresent(billing -> {
            if (billing.getStatus() == CallBillingStatus.RESERVED) {
                billing.setStatus(CallBillingStatus.PENDING_SETTLEMENT);
                billingRepository.saveAndFlush(billing);
            }
        });
    }

    /** Job: quyết toán các buổi đã xong hoặc đã qua khung vào phòng. */
    public int settleDue() {
        List<Long> interviewIds = billingRepository.findInterviewIdsByStatusIn(
                EnumSet.of(CallBillingStatus.RESERVED, CallBillingStatus.PENDING_SETTLEMENT), PageRequest.of(0, SETTLE_BATCH));
        int settled = 0;
        for (Long interviewId : interviewIds) {
            try {
                if (trySettle(interviewId, false)) settled++;
            } catch (RuntimeException exception) {
                log.error("Cannot settle call minutes of interview {}", interviewId, exception);
            }
        }
        return settled;
    }

    /**
     * Quyết toán nếu buổi đã xong và phòng đã đóng. Đồng bộ thời lượng với VideoSDK <b>ngoài</b> transaction rồi mới khóa
     * company → billing. Idempotent: số đã trừ là cộng dồn, gọi lại chỉ trừ phần chênh.
     *
     * @param force admin quyết toán tay: bỏ qua điều kiện "đã xong", dùng số liệu hiện có
     */
    public boolean trySettle(Long interviewId, boolean force) {
        Interview interview = transaction.execute(status -> interviewRepository.findById(interviewId).orElse(null));
        InterviewCallBilling snapshot = transaction.execute(status -> billingRepository.findByInterviewId(interviewId).orElse(null));
        if (interview == null || snapshot == null) return false;
        if (snapshot.getStatus() == CallBillingStatus.SETTLED || snapshot.getStatus() == CallBillingStatus.RELEASED) return false;
        Instant now = clock.instant();
        boolean done = interview.getStatus().isTerminal() || interview.getType() != InterviewType.ONLINE
                || !now.isBefore(interviewProperties.joinClosesAt(interview.getEndsAt()));
        if (!done && !force) return false;
        if (hasOpenRoom(interview) && !force) {
            callService.closeExpiredRooms();
            return false;
        }
        if (interview.getVideosdkRoomId() != null || interview.getCallDurationSeconds() > 0) {
            callService.syncCallStats(interviewId);
        }
        Boolean result = transaction.execute(status -> settle(interviewId, now));
        return Boolean.TRUE.equals(result);
    }

    private boolean settle(Long interviewId, Instant now) {
        InterviewCallBilling snapshot = billingRepository.findByInterviewId(interviewId).orElse(null);
        Interview interview = interviewRepository.findById(interviewId).orElse(null);
        if (snapshot == null || interview == null) return false;
        EffectivePlan plan = subscriptionService.lockEffective(snapshot.getCompanyId());
        InterviewCallBilling billing = billingRepository.findByInterviewIdForUpdate(interviewId).orElse(null);
        if (billing == null) return false;
        if (billing.getStatus() == CallBillingStatus.SETTLED || billing.getStatus() == CallBillingStatus.RELEASED) return false;
        long seconds = interview.getCallDurationSeconds();
        int billedMinutes = billableMinutes(seconds, properties.getCallMinutes().getMinBillableSeconds());
        int due = Math.max(0, billedMinutes - billing.getChargedMinutes() - billing.getShortfallMinutes());
        // Nhả phần đang giữ của chính buổi này trước khi tính còn lại của chu kỳ.
        billing.setReservedMinutes(0);
        billingRepository.saveAndFlush(billing);
        Long available = subscriptionService.availableMinutes(billing.getCompanyId(), plan);
        int charged = available == null ? due : (int) Math.min(due, Math.max(0, available));
        subscriptionService.record(plan, billing.getCompanyId(), SubscriptionFeature.INTERVIEW_MINUTES, charged,
                UsageRefType.INTERVIEW_CALL_BILLING, billing.getId(), null);
        billing.setBilledSeconds(seconds);
        billing.setBilledMinutes(billedMinutes);
        billing.setChargedMinutes(billing.getChargedMinutes() + charged);
        billing.setShortfallMinutes(billing.getShortfallMinutes() + (due - charged));
        billing.setSettledAt(now);
        billing.setSettleAttempts(billing.getSettleAttempts() + 1);
        billing.setLastError(null);
        billing.setStatus(billedMinutes == 0 && billing.getChargedMinutes() == 0
                ? CallBillingStatus.RELEASED : CallBillingStatus.SETTLED);
        billingRepository.saveAndFlush(billing);
        if (due > charged) {
            log.warn("Interview {} call minutes over quota by {} (company {})", interviewId, due - charged, billing.getCompanyId());
            events.publishEvent(new CallMinutesShortfallEvent(interviewId, billedMinutes, due - charged));
        }
        return true;
    }

    /** Dưới ngưỡng (thử mic/camera) không tính; còn lại làm tròn lên theo phút. */
    public static int billableMinutes(long seconds, int minBillableSeconds) {
        if (seconds < minBillableSeconds || seconds <= 0) return 0;
        return (int) ((seconds + 59) / 60);
    }

    /** Billing chờ quá lâu không quyết toán được — để admin xem. */
    public Instant staleBefore() {
        return clock.instant().minus(properties.getCallMinutes().getSettlementRetryHours(), ChronoUnit.HOURS);
    }

    private static boolean hasOpenRoom(Interview interview) {
        return interview.getVideosdkRoomId() != null && interview.getRoomClosedAt() == null;
    }
}

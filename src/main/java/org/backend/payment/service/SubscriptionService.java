package org.backend.payment.service;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.common.cache.CacheConfig;
import org.backend.common.dto.BaseFilter;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.dto.response.CompanySubscriptionResponse;
import org.backend.payment.dto.response.SubscriptionOverviewResponse;
import org.backend.payment.dto.response.SubscriptionPlanResponse;
import org.backend.payment.dto.response.SubscriptionQuoteResponse;
import org.backend.payment.entity.BillingPeriod;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.entity.SubscriptionUsage;
import org.backend.payment.enums.PurchaseType;
import org.backend.payment.enums.SubscriptionFeature;
import org.backend.payment.enums.SubscriptionStatus;
import org.backend.payment.enums.UsageRefType;
import org.backend.payment.repository.BillingPeriodRepository;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.payment.repository.InterviewCallBillingRepository;
import org.backend.payment.repository.SubscriptionPlanRepository;
import org.backend.payment.repository.SubscriptionUsageRepository;
import org.backend.post.repository.EmployerPostRepository;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Gói VIP của công ty (vip-subscription-design.md): gói đang hiệu lực, chu kỳ và hạn mức, báo giá mua / gia hạn /
 * nâng cấp, kích hoạt khi thanh toán thành công, hết hạn.
 *
 * <p>Thứ tự khóa: company → (post) → subscription. Mọi lần dùng hạn mức phải giữ khóa company để hai request song song
 * không vượt hạn mức.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {
    private static final int EXPIRE_BATCH = 100;

    private final SubscriptionPlanRepository planRepository;
    private final BillingPeriodRepository periodRepository;
    private final CompanySubscriptionRepository subscriptionRepository;
    private final SubscriptionUsageRepository usageRepository;
    private final InterviewCallBillingRepository billingRepository;
    private final CompanyRepository companyRepository;
    private final EmployerPostRepository postRepository;
    private final PaymentAccess access;
    private final PaymentProperties properties;
    private final CacheManager cacheManager;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    // ---------------------------------------------------------------- gói hiện tại & hạn mức

    /** Gói đang hiệu lực lúc này (không khóa). Đăng ký ACTIVE đã quá {@code endsAt} mà job chưa chạy coi như hết hạn. */
    @Transactional(readOnly = true)
    public EffectivePlan effective(Long companyId) {
        return effective(subscriptionRepository.findFirstByCompanyIdAndStatus(companyId, SubscriptionStatus.ACTIVE)
                .orElse(null), clock.instant());
    }

    /** Khóa company rồi đăng ký đang chạy; gọi trước khi dùng hạn mức. */
    @Transactional(propagation = Propagation.MANDATORY)
    public EffectivePlan lockEffective(Long companyId) {
        lockCompany(companyId);
        return effective(subscriptionRepository.findActiveForUpdate(companyId).orElse(null), clock.instant());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lockCompany(Long companyId) {
        companyRepository.findForUpdate(companyId);
    }

    /** Đã dùng trong chu kỳ hiện tại của gói. */
    public long used(Long companyId, EffectivePlan plan, SubscriptionFeature feature) {
        SubscriptionMath.Cycle cycle = plan.cycle();
        return plan.subscriptionId() == null
                ? usageRepository.sumUsedFree(companyId, feature, cycle.start(), cycle.end())
                : usageRepository.sumUsedBySubscription(plan.subscriptionId(), feature, cycle.start(), cycle.end());
    }

    /**
     * Dùng {@code quantity} lượt (đã giữ khóa từ {@link #lockEffective}). Hết lượt → 400 {@code SUBSCRIPTION_QUOTA_EXCEEDED}
     * kèm {@code {feature, limit, used, resetAt, upgradeSuggested}}.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public SubscriptionUsage consume(EffectivePlan plan, Long companyId, SubscriptionFeature feature, int quantity,
                                     UsageRefType refType, Long refId, Long actorId) {
        Integer limit = plan.limit(feature);
        if (limit != null) {
            long used = used(companyId, plan, feature);
            long reserved = feature == SubscriptionFeature.INTERVIEW_MINUTES ? billingRepository.sumReserved(companyId) : 0;
            if (used + reserved + quantity > limit) throw quotaExceeded(plan, feature, used + reserved);
        }
        return record(plan, companyId, feature, quantity, refType, refId, actorId);
    }

    /** Ghi lượt dùng không kiểm hạn mức (quyết toán phút: buổi gọi đã diễn ra). Bỏ qua khi {@code quantity <= 0}. */
    @Transactional(propagation = Propagation.MANDATORY)
    public SubscriptionUsage record(EffectivePlan plan, Long companyId, SubscriptionFeature feature, int quantity,
                                    UsageRefType refType, Long refId, Long actorId) {
        if (quantity <= 0) return null;
        return usageRepository.saveAndFlush(SubscriptionUsage.builder().companyId(companyId)
                .subscriptionId(plan.subscriptionId()).feature(feature).quantity(quantity).refType(refType).refId(refId)
                .usedAt(clock.instant()).createdByUserId(actorId).build());
    }

    /** Phút phỏng vấn còn dùng được (đã trừ phút đang giữ); {@code null} = không giới hạn. */
    public Long availableMinutes(Long companyId, EffectivePlan plan) {
        Integer limit = plan.interviewMinutes();
        if (limit == null) return null;
        return limit - used(companyId, plan, SubscriptionFeature.INTERVIEW_MINUTES) - billingRepository.sumReserved(companyId);
    }

    public BadRequestException quotaExceeded(EffectivePlan plan, SubscriptionFeature feature, long used) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("feature", feature.name());
        data.put("planCode", plan.planCode());
        data.put("limit", plan.limit(feature));
        data.put("used", used);
        data.put("resetAt", plan.cycle().end());
        data.put("upgradeSuggested", hasHigherPlan(plan.listingPriority()));
        return (BadRequestException) new BadRequestException(ErrorMessage.SUBSCRIPTION_QUOTA_EXCEEDED, feature.name())
                .withData(data);
    }

    // ---------------------------------------------------------------- API NTD

    @Transactional(readOnly = true)
    public SubscriptionOverviewResponse overview() {
        PaymentAccess.Actor actor = access.currentEmployer();
        return overview(actor.companyId(), actor.company().getName());
    }

    @Transactional(readOnly = true)
    public SubscriptionOverviewResponse overview(Long companyId, String companyName) {
        EffectivePlan plan = effective(companyId);
        SubscriptionMath.Cycle cycle = plan.cycle();

        long reservedInterviewMinutes = billingRepository.sumReserved(companyId);
        long usedPosts = used(companyId, plan, SubscriptionFeature.POST_PUBLISH);
        long usedFeatured = used(companyId, plan, SubscriptionFeature.FEATURED);
        long usedInterviewMinutes = used(companyId, plan, SubscriptionFeature.INTERVIEW_MINUTES);

        SubscriptionOverviewResponse.Quota posts = SubscriptionOverviewResponse.Quota.of(
                plan.postQuota(), usedPosts, 0);
        SubscriptionOverviewResponse.Quota featured = SubscriptionOverviewResponse.Quota.of(
                plan.featuredQuota(), usedFeatured, 0);
        SubscriptionOverviewResponse.Quota interviewMinutes = SubscriptionOverviewResponse.Quota.of(
                plan.interviewMinutes(), usedInterviewMinutes, reservedInterviewMinutes);

        return SubscriptionOverviewResponse.builder()
                .companyId(companyId)
                .companyName(companyName)
                .subscriptionId(plan.subscriptionId())
                .planCode(plan.planCode())
                .planName(plan.planName())
                .free(plan.free())
                .badgeLabel(plan.badgeLabel())
                .listingPriority(plan.listingPriority())
                .postVisibleDays(plan.postVisibleDays())
                .featuredDays(plan.featuredDays())
                .startsAt(plan.startsAt())
                .endsAt(plan.endsAt())
                .cycleStart(cycle.start())
                .cycleEnd(cycle.end())
                .posts(posts)
                .featured(featured)
                .interviewMinutes(interviewMinutes)
                .build();
    }

    /** Các gói đang bán + giá theo số tháng; đánh dấu gói hiện tại và loại mua được lúc này. */
    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> plans() {
        PaymentAccess.Actor actor = access.currentEmployer();
        EffectivePlan current = effective(actor.companyId());
        List<BillingPeriod> periods = periodRepository.findAllByActiveTrueOrderByMonthsAsc();
        List<SubscriptionPlan> availablePlans = planRepository.findAllByActiveTrueOrderBySortOrderAscIdAsc();
        List<SubscriptionPlanResponse> responses = new ArrayList<>(availablePlans.size());

        for (SubscriptionPlan plan : availablePlans) {
            boolean isCurrent = Objects.equals(plan.getCode(), current.planCode());
            PurchaseType type = null;
            List<SubscriptionPlanResponse.Price> prices = List.of();

            if (!plan.isFree()) {
                type = purchaseType(plan, current);
                List<SubscriptionPlanResponse.Price> periodPrices = new ArrayList<>(periods.size());
                for (BillingPeriod period : periods) {
                    periodPrices.add(SubscriptionPlanResponse.Price.of(plan, period));
                }
                prices = List.copyOf(periodPrices);
            }

            SubscriptionPlanResponse response = SubscriptionPlanResponse.base(plan)
                    .current(isCurrent)
                    .purchaseType(type)
                    .prices(prices)
                    .build();
            responses.add(response);
        }

        return List.copyOf(responses);
    }

    @Transactional(readOnly = true)
    public SubscriptionQuoteResponse quote(String planCode, Integer months) {
        PaymentAccess.Actor actor = access.currentEmployer();
        return quote(actor.companyId(), planCode, months);
    }

    /**
     * Báo giá cho công ty lúc này. Dùng lại khi tạo đơn (dưới khóa company) để số tiền trên đơn đúng bằng báo giá.
     */
    public SubscriptionQuoteResponse quote(Long companyId, String planCode, Integer months) {
        SubscriptionPlan plan = purchasablePlan(planCode);
        BillingPeriod period = activePeriod(months);
        Instant now = clock.instant();
        CompanySubscription current = subscriptionRepository
                .findFirstByCompanyIdAndStatus(companyId, SubscriptionStatus.ACTIVE)
                .filter(subscription -> subscription.getEndsAt().isAfter(now)).orElse(null);
        EffectivePlan effective = effective(current, now);
        PurchaseType type = purchaseType(plan, effective);
        if (type == null) {
            throw new BadRequestException(ErrorMessage.SUBSCRIPTION_DOWNGRADE_NOT_ALLOWED, effective.planName())
                    .withData(Map.of("currentPlanCode", effective.planCode(), "currentEndsAt", effective.endsAt()));
        }
        long list = SubscriptionMath.listAmount(plan.getMonthlyPrice(), period.getMonths());
        long discount = SubscriptionMath.discountAmount(list, period.getDiscountPercent());
        long credit = type == PurchaseType.UPGRADE
                ? SubscriptionMath.remainingCredit(current.getAmountPaid(), current.getStartsAt(), current.getEndsAt(), now)
                : 0;
        long amount = SubscriptionMath.payable(list, discount, credit, properties.getMinOrderAmount());
        Instant startsAt = type == PurchaseType.RENEW ? current.getEndsAt() : now;
        return SubscriptionQuoteResponse.builder().planId(plan.getId()).planCode(plan.getCode()).planName(plan.getName())
                .months(period.getMonths()).purchaseType(type).monthlyPrice(plan.getMonthlyPrice()).listAmount(list)
                .discountPercent(period.getDiscountPercent()).discountAmount(discount).creditAmount(credit).amount(amount)
                .startsAt(startsAt).endsAt(SubscriptionMath.plusMonths(startsAt, period.getMonths()))
                .currentPlanCode(effective.planCode()).currentSubscriptionId(effective.subscriptionId())
                .currentEndsAt(effective.endsAt())
                .build();
    }

    @Transactional(readOnly = true)
    public List<CompanySubscriptionResponse> history(Instant createdFrom, Instant createdTo) {
        BaseFilter.validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        PaymentAccess.Actor actor = access.currentEmployer();
        Long companyId = actor.companyId();
        List<CompanySubscription> subscriptions;

        if (createdFrom == null && createdTo == null) {
            subscriptions = subscriptionRepository.findAllByCompanyIdOrderByStartsAtDescIdDesc(companyId);
        } else {
            Specification<CompanySubscription> filter = (root, query, cb) -> {
                Predicate conditions = cb.equal(root.get("companyId"), companyId);

                if (createdFrom != null) {
                    conditions = cb.and(conditions, cb.greaterThanOrEqualTo(root.get("createdAt"), createdFrom));
                }
                if (createdTo != null) {
                    conditions = cb.and(conditions, cb.lessThan(root.get("createdAt"), createdTo));
                }

                return conditions;
            };
            Sort newestFirst = Sort.by(Sort.Direction.DESC, "startsAt", "id");
            subscriptions = subscriptionRepository.findAll(filter, newestFirst);
        }

        List<CompanySubscriptionResponse> history = new ArrayList<>(subscriptions.size());
        for (CompanySubscription subscription : subscriptions) {
            history.add(CompanySubscriptionResponse.from(subscription));
        }
        return List.copyOf(history);
    }

    public List<CompanySubscriptionResponse> history() {
        return history(null, null);
    }

    // ---------------------------------------------------------------- kích hoạt / tặng / hết hạn

    /**
     * Kích hoạt gói theo snapshot của đơn vừa SUCCESS (gọi trong transaction của {@code PaymentResultProcessor}, đơn đã
     * bị khóa). Gói hiện tại đổi kể từ lúc báo giá → vẫn kích hoạt theo snapshot, ghi chú cho admin; trường hợp không áp
     * được (gói đang chạy cao hơn) → đánh dấu đơn cần xem xét.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public CompanySubscription activate(PaymentOrder order) {
        if (order.getSubscriptionId() != null) {
            return subscriptionRepository.findById(order.getSubscriptionId()).orElse(null);
        }
        SubscriptionPlan plan = order.getPlanId() == null ? null : planRepository.findById(order.getPlanId()).orElse(null);
        if (plan == null || plan.isFree()) {
            flagOrder(order, "Paid order has no purchasable plan; grant manually");
            return null;
        }
        long value = order.getListAmount() - order.getDiscountAmount();
        Applied applied = apply(order.getCompanyId(), plan, order.getMonths(), value, order.getCreditAmount(),
                order.getReplacesSubscriptionId(), order.getId(), null, null);
        if (applied.problem() != null) {
            flagOrder(order, applied.problem());
            return null;
        }
        order.setSubscriptionId(applied.subscription().getId());
        if (applied.note() != null) order.setNote(truncate(join(order.getNote(), applied.note()), 500));
        return applied.subscription();
    }

    /** Admin tặng / gia hạn tay (giá trị 0đ — không tạo bù trừ khi nâng cấp sau này). */
    @Transactional(propagation = Propagation.MANDATORY)
    public CompanySubscription grant(Long companyId, String planCode, Integer months, String reason, Long adminUserId) {
        SubscriptionPlan plan = planRepository.findByCode(normalize(planCode))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.SUBSCRIPTION_PLAN_NOT_FOUND));
        if (plan.isFree()) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PLAN_NOT_PURCHASABLE);
        if (months == null || months < 1 || months > 36) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PERIOD_INVALID);
        Applied applied = apply(companyId, plan, months, 0, 0, null, null, adminUserId, reason);
        if (applied.problem() != null) {
            throw new BadRequestException(ErrorMessage.SUBSCRIPTION_DOWNGRADE_NOT_ALLOWED, applied.currentPlanName());
        }
        return applied.subscription();
    }

    /** Job: chuyển đăng ký quá hạn sang EXPIRED; trả về id các đăng ký vừa hết hạn để gửi email. */
    public List<Long> expireDue() {
        Instant now = clock.instant();
        List<Long> ids = subscriptionRepository.findDueToExpire(now, PageRequest.of(0, EXPIRE_BATCH));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        return ids.stream().filter(id -> Boolean.TRUE.equals(transaction.execute(status -> {
            CompanySubscription subscription = subscriptionRepository.findById(id).orElse(null);
            if (subscription == null) return false;
            lockCompany(subscription.getCompanyId());
            subscription = subscriptionRepository.findActiveForUpdate(subscription.getCompanyId()).orElse(null);
            if (subscription == null || !subscription.getId().equals(id) || subscription.getEndsAt().isAfter(now)) return false;
            subscription.setStatus(SubscriptionStatus.EXPIRED);
            subscriptionRepository.saveAndFlush(subscription);
            return true;
        }))).toList();
    }

    // ---------------------------------------------------------------- nội bộ

    private record Applied(CompanySubscription subscription, String note, String problem, String currentPlanName) {
    }

    private Applied apply(Long companyId, SubscriptionPlan plan, int months, long value, long credit,
                          Long quotedSubscriptionId, Long orderId, Long adminUserId, String reason) {
        lockCompany(companyId);
        Instant now = clock.instant();
        CompanySubscription current = subscriptionRepository.findActiveForUpdate(companyId).orElse(null);
        if (current != null && !current.getEndsAt().isAfter(now)) {
            current.setStatus(SubscriptionStatus.EXPIRED);
            subscriptionRepository.saveAndFlush(current);
            current = null;
        }
        String note = null;
        if (!Objects.equals(quotedSubscriptionId, current == null ? null : current.getId())) {
            note = "Active subscription changed since quote (quoted " + quotedSubscriptionId + ", now "
                    + (current == null ? null : current.getId()) + "); credit " + credit + " kept from quote";
        }
        if (current != null && Objects.equals(current.getPlanId(), plan.getId())) {
            current.setEndsAt(SubscriptionMath.plusMonths(current.getEndsAt(), months));
            current.setMonths(current.getMonths() + months);
            current.setAmountPaid(current.getAmountPaid() + value);
            current.setExpiringNotifiedAt(null);
            if (orderId != null) current.setLastPaymentOrderId(orderId);
            if (adminUserId != null) {
                current.setGrantedByUserId(adminUserId);
                current.setNote(truncate(join(current.getNote(), "Extended " + months + "m by admin: " + reason), 500));
            }
            return new Applied(subscriptionRepository.saveAndFlush(current), note, null, null);
        }
        if (current != null && plan.getListingPriority() <= current.getListingPriority()) {
            return new Applied(null, null, "Paid plan " + plan.getCode() + " is not higher than active "
                    + current.getPlanCode() + " (subscription " + current.getId() + ")", current.getPlanName());
        }
        if (current != null) {
            current.setStatus(SubscriptionStatus.REPLACED);
            subscriptionRepository.saveAndFlush(current);
        }
        CompanySubscription created = subscriptionRepository.saveAndFlush(CompanySubscription.builder()
                .companyId(companyId).planId(plan.getId()).planCode(plan.getCode()).planName(plan.getName())
                .postQuota(plan.getPostQuota()).featuredQuota(plan.getFeaturedQuota()).featuredDays(plan.getFeaturedDays())
                .interviewMinutes(plan.getInterviewMinutes()).postVisibleDays(plan.getPostVisibleDays())
                .listingPriority(plan.getListingPriority()).badgeLabel(plan.getBadgeLabel()).months(months)
                .startsAt(now).endsAt(SubscriptionMath.plusMonths(now, months)).status(SubscriptionStatus.ACTIVE)
                .amountPaid(value).creditApplied(current == null ? 0 : credit).lastPaymentOrderId(orderId)
                .grantedByUserId(adminUserId)
                .note(adminUserId == null ? null : truncate("Granted by admin: " + reason, 500))
                .build());
        if (current != null) {
            current.setReplacedById(created.getId());
            subscriptionRepository.saveAndFlush(current);
        }
        promoteVisiblePosts(companyId, plan, now);
        return new Applied(created, note, null, null);
    }

    /** Lên gói cao hơn: các tin đang hiển thị được ưu tiên ngay theo gói mới (không bao giờ hạ). */
    private void promoteVisiblePosts(Long companyId, SubscriptionPlan plan, Instant now) {
        if (postRepository.promoteVisiblePosts(companyId, plan.getListingPriority(), plan.getCode(), now) > 0) {
            Cache cache = cacheManager.getCache(CacheConfig.PUBLIC_POST_SEARCH);
            if (cache != null) cache.clear();
        }
    }

    private EffectivePlan effective(CompanySubscription subscription, Instant now) {
        if (subscription != null && subscription.getEndsAt().isAfter(now)) {
            return EffectivePlan.of(subscription,
                    SubscriptionMath.paidCycle(subscription.getStartsAt(), subscription.getEndsAt(), now));
        }
        SubscriptionPlan free = planRepository.findFirstByFreeTrue()
                .orElseThrow(() -> new IllegalStateException("FREE subscription plan is missing"));
        return EffectivePlan.free(free, SubscriptionMath.calendarCycle(now));
    }

    /** null: không mua được lúc này (thấp hơn hoặc ngang gói đang chạy mà khác gói). */
    private static PurchaseType purchaseType(SubscriptionPlan plan, EffectivePlan current) {
        if (current.free()) return PurchaseType.NEW;
        if (Objects.equals(plan.getCode(), current.planCode())) return PurchaseType.RENEW;
        return plan.getListingPriority() > current.listingPriority() ? PurchaseType.UPGRADE : null;
    }

    private boolean hasHigherPlan(int priority) {
        return planRepository.findAllByActiveTrueOrderBySortOrderAscIdAsc().stream()
                .anyMatch(plan -> !plan.isFree() && plan.getListingPriority() > priority);
    }

    private SubscriptionPlan purchasablePlan(String planCode) {
        SubscriptionPlan plan = planRepository.findByCode(normalize(planCode))
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.SUBSCRIPTION_PLAN_NOT_FOUND));
        if (plan.isFree()) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PLAN_NOT_PURCHASABLE);
        if (!plan.isActive()) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PLAN_INACTIVE);
        return plan;
    }

    private BillingPeriod activePeriod(Integer months) {
        if (months == null) throw new BadRequestException(ErrorMessage.SUBSCRIPTION_PERIOD_NOT_FOUND);
        return periodRepository.findByMonthsAndActiveTrue(months)
                .orElseThrow(() -> new BadRequestException(ErrorMessage.SUBSCRIPTION_PERIOD_NOT_FOUND));
    }

    private void flagOrder(PaymentOrder order, String reason) {
        log.warn("Payment {} paid but subscription not applied: {}", order.getCode(), reason);
        order.setReviewRequiredAt(clock.instant());
        order.setReviewReason(truncate(reason, 255));
    }

    private static String normalize(String code) {
        return StringUtils.hasText(code) ? code.trim().toUpperCase() : "";
    }

    private static String join(String a, String b) {
        return StringUtils.hasText(a) ? a + "; " + b : b;
    }

    static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}

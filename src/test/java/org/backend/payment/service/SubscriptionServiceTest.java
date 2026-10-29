package org.backend.payment.service;

import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.config.PaymentProperties;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SubscriptionServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-15T03:00:00Z");
    private static final long COMPANY = 3L;

    private final SubscriptionPlanRepository plans = mock(SubscriptionPlanRepository.class);
    private final BillingPeriodRepository periods = mock(BillingPeriodRepository.class);
    private final CompanySubscriptionRepository subscriptions = mock(CompanySubscriptionRepository.class);
    private final SubscriptionUsageRepository usages = mock(SubscriptionUsageRepository.class);
    private final InterviewCallBillingRepository billings = mock(InterviewCallBillingRepository.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final List<CompanySubscription> saved = new ArrayList<>();
    private SubscriptionService service;

    private final SubscriptionPlan free = SubscriptionPlan.builder().id(1L).code("FREE").name("Miễn phí").monthlyPrice(0L)
            .postQuota(3).featuredQuota(0).featuredDays(7).interviewMinutes(30).postVisibleDays(15).listingPriority(0)
            .free(true).active(true).build();
    private final SubscriptionPlan vip = SubscriptionPlan.builder().id(2L).code("VIP").name("VIP").monthlyPrice(299_000L)
            .postQuota(20).featuredQuota(3).featuredDays(7).interviewMinutes(300).postVisibleDays(30).listingPriority(1)
            .badgeLabel("Nhà tuyển dụng VIP").active(true).build();
    private final SubscriptionPlan superVip = SubscriptionPlan.builder().id(3L).code("SUPER_VIP").name("Siêu VIP")
            .monthlyPrice(699_000L).featuredDays(7).postVisibleDays(60).listingPriority(2).active(true).build();

    @BeforeEach
    void setUp() {
        PaymentProperties properties = new PaymentProperties();
        service = new SubscriptionService(plans, periods, subscriptions, usages, billings, mock(CompanyRepository.class),
                posts, mock(PaymentAccess.class), properties, mock(CacheManager.class), mock(PlatformTransactionManager.class),
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(plans.findFirstByFreeTrue()).thenReturn(Optional.of(free));
        when(plans.findByCode("VIP")).thenReturn(Optional.of(vip));
        when(plans.findByCode("SUPER_VIP")).thenReturn(Optional.of(superVip));
        when(plans.findByCode("FREE")).thenReturn(Optional.of(free));
        when(plans.findById(2L)).thenReturn(Optional.of(vip));
        when(plans.findById(3L)).thenReturn(Optional.of(superVip));
        when(plans.findAllByActiveTrueOrderBySortOrderAscIdAsc()).thenReturn(List.of(free, vip, superVip));
        when(periods.findByMonthsAndActiveTrue(1)).thenReturn(Optional.of(period(1, 0)));
        when(periods.findByMonthsAndActiveTrue(6)).thenReturn(Optional.of(period(6, 10)));
        when(subscriptions.saveAndFlush(any())).thenAnswer(invocation -> {
            CompanySubscription s = invocation.getArgument(0);
            if (s.getId() == null) s.setId(100L + saved.size());
            saved.add(s);
            return s;
        });
        when(usages.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static BillingPeriod period(int months, int discount) {
        return BillingPeriod.builder().months(months).discountPercent(discount).active(true).build();
    }

    /** VIP 1 tháng 299.000đ, bắt đầu 10 ngày trước, còn 20/30 ngày. */
    private CompanySubscription activeVip() {
        Instant start = NOW.minusSeconds(10L * 86_400);
        CompanySubscription current = CompanySubscription.builder().id(50L).companyId(COMPANY).planId(2L).planCode("VIP")
                .planName("VIP").postQuota(20).featuredQuota(3).featuredDays(7).interviewMinutes(300).postVisibleDays(30)
                .listingPriority(1).months(1).startsAt(start).endsAt(start.plusSeconds(30L * 86_400))
                .status(SubscriptionStatus.ACTIVE).amountPaid(299_000L).build();
        when(subscriptions.findFirstByCompanyIdAndStatus(COMPANY, SubscriptionStatus.ACTIVE)).thenReturn(Optional.of(current));
        when(subscriptions.findActiveForUpdate(COMPANY)).thenReturn(Optional.of(current));
        return current;
    }

    @Test
    void newPurchaseFromFreeAppliesDiscount() {
        SubscriptionQuoteResponse quote = service.quote(COMPANY, "vip", 6);
        assertEquals(PurchaseType.NEW, quote.getPurchaseType());
        assertEquals(1_794_000, quote.getListAmount());
        assertEquals(179_400, quote.getDiscountAmount());
        assertEquals(1_614_600, quote.getAmount());
        assertEquals(NOW, quote.getStartsAt());
        assertEquals("FREE", quote.getCurrentPlanCode());
    }

    @Test
    void renewStartsAtCurrentEnd() {
        CompanySubscription current = activeVip();
        SubscriptionQuoteResponse quote = service.quote(COMPANY, "VIP", 1);
        assertEquals(PurchaseType.RENEW, quote.getPurchaseType());
        assertEquals(0, quote.getCreditAmount());
        assertEquals(299_000, quote.getAmount());
        assertEquals(current.getEndsAt(), quote.getStartsAt());
    }

    @Test
    void upgradeSubtractsRemainingValue() {
        activeVip();
        SubscriptionQuoteResponse quote = service.quote(COMPANY, "SUPER_VIP", 1);
        assertEquals(PurchaseType.UPGRADE, quote.getPurchaseType());
        assertEquals(199_000, quote.getCreditAmount());
        assertEquals(500_000, quote.getAmount());
        assertEquals(50L, quote.getCurrentSubscriptionId());
    }

    @Test
    void downgradeAndFreePlanAreRejected() {
        CompanySubscription current = activeVip();
        current.setPlanId(3L);
        current.setPlanCode("SUPER_VIP");
        current.setListingPriority(2);
        BadRequestException downgrade = assertThrows(BadRequestException.class, () -> service.quote(COMPANY, "VIP", 1));
        assertEquals(ErrorMessage.SUBSCRIPTION_DOWNGRADE_NOT_ALLOWED, downgrade.getErrorMessage());
        BadRequestException freePlan = assertThrows(BadRequestException.class, () -> service.quote(COMPANY, "FREE", 1));
        assertEquals(ErrorMessage.SUBSCRIPTION_PLAN_NOT_PURCHASABLE, freePlan.getErrorMessage());
        BadRequestException months = assertThrows(BadRequestException.class, () -> service.quote(COMPANY, "SUPER_VIP", 2));
        assertEquals(ErrorMessage.SUBSCRIPTION_PERIOD_NOT_FOUND, months.getErrorMessage());
    }

    @Test
    void expiredActiveRowCountsAsFree() {
        CompanySubscription current = activeVip();
        current.setEndsAt(NOW.minusSeconds(1));
        EffectivePlan plan = service.effective(COMPANY);
        assertNull(plan.subscriptionId());
        assertEquals("FREE", plan.planCode());
        assertEquals(Instant.parse("2026-10-31T17:00:00Z"), plan.cycle().start());
    }

    @Test
    void consumeThrowsQuotaExceededWithDetails() {
        EffectivePlan plan = service.effective(COMPANY);
        when(usages.sumUsedFree(eq(COMPANY), eq(SubscriptionFeature.POST_PUBLISH), any(), any())).thenReturn(3L);
        BadRequestException exception = assertThrows(BadRequestException.class, () -> service.consume(plan, COMPANY,
                SubscriptionFeature.POST_PUBLISH, 1, UsageRefType.POST_PUBLICATION, 9L, 7L));
        assertEquals(ErrorMessage.SUBSCRIPTION_QUOTA_EXCEEDED, exception.getErrorMessage());
        @SuppressWarnings("unchecked")
        Map<String, Object> data = (Map<String, Object>) exception.getData();
        assertEquals("POST_PUBLISH", data.get("feature"));
        assertEquals(3, data.get("limit"));
        assertEquals(3L, data.get("used"));
        assertEquals(Instant.parse("2026-11-30T17:00:00Z"), data.get("resetAt"));
        assertEquals(true, data.get("upgradeSuggested"));
        verify(usages, never()).saveAndFlush(any());
    }

    @Test
    void interviewMinutesCountReservations() {
        CompanySubscription current = activeVip();
        EffectivePlan plan = service.effective(COMPANY);
        when(usages.sumUsedBySubscription(eq(current.getId()), eq(SubscriptionFeature.INTERVIEW_MINUTES), any(), any()))
                .thenReturn(200L);
        when(billings.sumReserved(COMPANY)).thenReturn(90L);
        assertEquals(10L, service.availableMinutes(COMPANY, plan));
        assertThrows(BadRequestException.class, () -> service.consume(plan, COMPANY, SubscriptionFeature.INTERVIEW_MINUTES,
                11, UsageRefType.INTERVIEW_CALL_BILLING, 1L, null));
        SubscriptionUsage usage = service.consume(plan, COMPANY, SubscriptionFeature.INTERVIEW_MINUTES, 10,
                UsageRefType.INTERVIEW_CALL_BILLING, 1L, null);
        assertEquals(50L, usage.getSubscriptionId());
    }

    @Test
    void unlimitedPlanNeverBlocks() {
        CompanySubscription current = activeVip();
        current.setPostQuota(null);
        EffectivePlan plan = service.effective(COMPANY);
        assertNotNull(service.consume(plan, COMPANY, SubscriptionFeature.POST_PUBLISH, 1, UsageRefType.POST_PUBLICATION, 1L, 7L));
        verify(usages, never()).sumUsedBySubscription(anyLong(), any(), any(), any());
    }

    @Test
    void activateNewOrderCreatesSubscription() {
        PaymentOrder order = order("VIP", 2L, PurchaseType.NEW, 1_794_000L, 179_400L, 0L, null, 6);
        CompanySubscription created = service.activate(order);
        assertEquals(SubscriptionStatus.ACTIVE, created.getStatus());
        assertEquals(NOW, created.getStartsAt());
        assertEquals(Instant.parse("2027-05-15T03:00:00Z"), created.getEndsAt());
        assertEquals(1_614_600L, created.getAmountPaid());
        assertEquals(20, created.getPostQuota());
        assertEquals(created.getId(), order.getSubscriptionId());
        assertNull(order.getReviewRequiredAt());
    }

    @Test
    void activateRenewExtendsSameRow() {
        CompanySubscription current = activeVip();
        Instant oldEnd = current.getEndsAt();
        PaymentOrder order = order("VIP", 2L, PurchaseType.RENEW, 299_000L, 0L, 0L, 50L, 1);
        CompanySubscription result = service.activate(order);
        assertEquals(50L, result.getId());
        assertEquals(SubscriptionMath.plusMonths(oldEnd, 1), result.getEndsAt());
        assertEquals(598_000L, result.getAmountPaid());
        assertEquals(2, result.getMonths());
    }

    @Test
    void activateUpgradeReplacesCurrent() {
        CompanySubscription current = activeVip();
        PaymentOrder order = order("SUPER_VIP", 3L, PurchaseType.UPGRADE, 699_000L, 0L, 199_000L, 50L, 1);
        CompanySubscription created = service.activate(order);
        assertEquals(SubscriptionStatus.REPLACED, current.getStatus());
        assertEquals(created.getId(), current.getReplacedById());
        assertEquals("SUPER_VIP", created.getPlanCode());
        assertNull(created.getPostQuota());
        assertEquals(199_000L, created.getCreditApplied());
        assertEquals(NOW, created.getStartsAt());
        verify(posts).promoteVisiblePosts(eq(COMPANY), eq(2), eq("SUPER_VIP"), eq(NOW));
    }

    @Test
    void lowerPlanPaidWhileHigherActiveIsFlaggedForReview() {
        CompanySubscription current = activeVip();
        current.setPlanId(3L);
        current.setPlanCode("SUPER_VIP");
        current.setListingPriority(2);
        PaymentOrder order = order("VIP", 2L, PurchaseType.NEW, 299_000L, 0L, 0L, null, 1);
        assertNull(service.activate(order));
        assertNotNull(order.getReviewRequiredAt());
        assertNull(order.getSubscriptionId());
        assertEquals(SubscriptionStatus.ACTIVE, current.getStatus());
    }

    @Test
    void activateIsIdempotent() {
        PaymentOrder order = order("VIP", 2L, PurchaseType.NEW, 299_000L, 0L, 0L, null, 1);
        order.setSubscriptionId(77L);
        service.activate(order);
        verify(subscriptions, never()).saveAndFlush(any());
    }

    private static PaymentOrder order(String planCode, Long planId, PurchaseType type, long list, long discount, long credit,
                                      Long replaces, int months) {
        return PaymentOrder.builder().id(5L).code("SH5").companyId(COMPANY).planId(planId).planCode(planCode)
                .planName(planCode).months(months).purchaseType(type).listAmount(list).discountAmount(discount)
                .creditAmount(credit).replacesSubscriptionId(replaces).amountVnd(list - discount - credit).build();
    }
}

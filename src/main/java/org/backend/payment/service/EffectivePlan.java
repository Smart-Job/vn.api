package org.backend.payment.service;

import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.enums.SubscriptionFeature;

import java.time.Instant;

/**
 * Gói đang có hiệu lực của công ty: gói trả phí đang chạy, hoặc gói Miễn phí. Hạn mức {@code null} = không giới hạn.
 *
 * @param subscriptionId null khi đang dùng gói Miễn phí
 */
public record EffectivePlan(
        Long subscriptionId,
        String planCode,
        String planName,
        boolean free,
        Integer postQuota,
        Integer featuredQuota,
        int featuredDays,
        Integer interviewMinutes,
        int postVisibleDays,
        int listingPriority,
        String badgeLabel,
        Instant startsAt,
        Instant endsAt,
        SubscriptionMath.Cycle cycle) {

    public Integer limit(SubscriptionFeature feature) {
        return switch (feature) {
            case POST_PUBLISH -> postQuota;
            case FEATURED -> featuredQuota;
            case INTERVIEW_MINUTES -> interviewMinutes;
        };
    }

    static EffectivePlan of(CompanySubscription s, SubscriptionMath.Cycle cycle) {
        return new EffectivePlan(s.getId(), s.getPlanCode(), s.getPlanName(), false, s.getPostQuota(), s.getFeaturedQuota(),
                s.getFeaturedDays(), s.getInterviewMinutes(), s.getPostVisibleDays(), s.getListingPriority(), s.getBadgeLabel(),
                s.getStartsAt(), s.getEndsAt(), cycle);
    }

    static EffectivePlan free(SubscriptionPlan plan, SubscriptionMath.Cycle cycle) {
        return new EffectivePlan(null, plan.getCode(), plan.getName(), true, plan.getPostQuota(), plan.getFeaturedQuota(),
                plan.getFeaturedDays(), plan.getInterviewMinutes(), plan.getPostVisibleDays(), plan.getListingPriority(),
                plan.getBadgeLabel(), null, null, cycle);
    }
}

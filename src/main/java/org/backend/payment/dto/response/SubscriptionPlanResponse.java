package org.backend.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.payment.entity.BillingPeriod;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.enums.PurchaseType;
import org.backend.payment.service.SubscriptionMath;

import java.util.List;

/** Một gói và giá theo từng số tháng (chưa trừ bù trừ — số chính xác lấy ở {@code /subscription/quote}). */
@Getter
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SubscriptionPlanResponse {
    private Long id;
    private String code;
    private String name;
    private String description;
    private long monthlyPrice;
    /** {@code null} = không giới hạn. */
    private Integer postQuota;
    private Integer featuredQuota;
    private int featuredDays;
    private Integer interviewMinutes;
    private int postVisibleDays;
    private int listingPriority;
    private String badgeLabel;
    private boolean free;
    private Integer sortOrder;
    /** Chỉ trả cho admin. */
    private Boolean active;
    /** Gói công ty đang dùng (chỉ phía NTD). */
    private Boolean current;
    /** NEW / RENEW / UPGRADE nếu mua được lúc này; {@code null} = không mua được (gói Miễn phí hoặc thấp hơn gói đang dùng). */
    private PurchaseType purchaseType;
    private List<Price> prices;

    public record Price(int months, int discountPercent, long listAmount, long discountAmount, long amount) {
        public static Price of(SubscriptionPlan plan, BillingPeriod period) {
            long list = SubscriptionMath.listAmount(plan.getMonthlyPrice(), period.getMonths());
            long discount = SubscriptionMath.discountAmount(list, period.getDiscountPercent());
            return new Price(period.getMonths(), period.getDiscountPercent(), list, discount, list - discount);
        }
    }

    public static SubscriptionPlanResponseBuilder base(SubscriptionPlan plan) {
        return SubscriptionPlanResponse.builder().id(plan.getId()).code(plan.getCode()).name(plan.getName())
                .description(plan.getDescription()).monthlyPrice(plan.getMonthlyPrice()).postQuota(plan.getPostQuota())
                .featuredQuota(plan.getFeaturedQuota()).featuredDays(plan.getFeaturedDays())
                .interviewMinutes(plan.getInterviewMinutes()).postVisibleDays(plan.getPostVisibleDays())
                .listingPriority(plan.getListingPriority()).badgeLabel(plan.getBadgeLabel()).free(plan.isFree())
                .sortOrder(plan.getSortOrder());
    }

    public static SubscriptionPlanResponse forAdmin(SubscriptionPlan plan, List<BillingPeriod> periods) {
        return base(plan).active(plan.isActive())
                .prices(plan.isFree() ? List.of() : periods.stream().map(period -> Price.of(plan, period)).toList())
                .build();
    }
}

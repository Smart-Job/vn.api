package org.backend.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.enums.SubscriptionStatus;

import java.time.Instant;

/** Một lần mua / gia hạn / được tặng gói. */
@Getter
@Builder(toBuilder = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CompanySubscriptionResponse {
    private Long id;
    private Long companyId;
    private String companyName;
    private String planCode;
    private String planName;
    private Integer postQuota;
    private Integer featuredQuota;
    private Integer interviewMinutes;
    private Integer postVisibleDays;
    private Integer listingPriority;
    private String badgeLabel;
    private Integer months;
    private Instant startsAt;
    private Instant endsAt;
    private SubscriptionStatus status;
    private Long amountPaid;
    private Long creditApplied;
    private Long lastPaymentOrderId;
    /** Admin tặng / gia hạn tay. */
    private boolean granted;
    private Long replacedById;
    private String note;
    private Instant createdAt;

    public static CompanySubscriptionResponse from(CompanySubscription s) {
        return CompanySubscriptionResponse.builder().id(s.getId()).companyId(s.getCompanyId()).planCode(s.getPlanCode())
                .planName(s.getPlanName()).postQuota(s.getPostQuota()).featuredQuota(s.getFeaturedQuota())
                .interviewMinutes(s.getInterviewMinutes()).postVisibleDays(s.getPostVisibleDays())
                .listingPriority(s.getListingPriority()).badgeLabel(s.getBadgeLabel()).months(s.getMonths())
                .startsAt(s.getStartsAt()).endsAt(s.getEndsAt()).status(s.getStatus()).amountPaid(s.getAmountPaid())
                .creditApplied(s.getCreditApplied()).lastPaymentOrderId(s.getLastPaymentOrderId())
                .granted(s.getGrantedByUserId() != null).replacedById(s.getReplacedById()).createdAt(s.getCreatedAt())
                .build();
    }

    /** Admin thấy thêm ghi chú (lý do tặng, chênh lệch khi kích hoạt). */
    public static CompanySubscriptionResponse forAdmin(CompanySubscription s, String companyName) {
        return from(s).toBuilder().companyName(companyName).note(s.getNote()).build();
    }
}

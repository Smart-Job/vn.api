package org.backend.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/** Gói hiện tại của công ty và hạn mức trong chu kỳ. {@code limit = null} là không giới hạn. */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SubscriptionOverviewResponse {
    private Long companyId;
    private String companyName;
    private Long subscriptionId;
    private String planCode;
    private String planName;
    private boolean free;
    private String badgeLabel;
    private int listingPriority;
    private int postVisibleDays;
    private int featuredDays;
    private Instant startsAt;
    private Instant endsAt;
    private Instant cycleStart;
    /** Hạn mức được cấp lại lúc này. */
    private Instant cycleEnd;
    private Quota posts;
    private Quota featured;
    private Quota interviewMinutes;

    public record Quota(Integer limit, long used, Long remaining, Long reserved) {
        public static Quota of(Integer limit, long used, long reserved) {
            return new Quota(limit, used, limit == null ? null : Math.max(0, limit - used - reserved),
                    reserved > 0 ? reserved : null);
        }
    }
}

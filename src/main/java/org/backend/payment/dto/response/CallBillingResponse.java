package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.payment.entity.InterviewCallBilling;
import org.backend.payment.enums.CallBillingStatus;

import java.time.Instant;

/** Phút phỏng vấn online của một buổi: đang giữ, đã trừ vào hạn mức, vượt hạn mức. */
@Getter
@Builder
public class CallBillingResponse {
    private Long id;
    private Long interviewId;
    private Long companyId;
    private CallBillingStatus status;
    private Integer reservedMinutes;
    private Long billedSeconds;
    private Integer billedMinutes;
    private Integer chargedMinutes;
    private Integer shortfallMinutes;
    private Instant settledAt;
    private Integer settleAttempts;
    private String lastError;
    private Instant createdAt;
    private Instant lastModifiedAt;

    public static CallBillingResponse from(InterviewCallBilling billing) {
        return CallBillingResponse.builder().id(billing.getId()).interviewId(billing.getInterviewId())
                .companyId(billing.getCompanyId()).status(billing.getStatus()).reservedMinutes(billing.getReservedMinutes())
                .billedSeconds(billing.getBilledSeconds()).billedMinutes(billing.getBilledMinutes())
                .chargedMinutes(billing.getChargedMinutes()).shortfallMinutes(billing.getShortfallMinutes())
                .settledAt(billing.getSettledAt()).settleAttempts(billing.getSettleAttempts()).lastError(billing.getLastError())
                .createdAt(billing.getCreatedAt()).lastModifiedAt(billing.getLastModifiedAt()).build();
    }
}

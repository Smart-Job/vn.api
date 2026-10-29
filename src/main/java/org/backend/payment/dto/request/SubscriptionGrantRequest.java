package org.backend.payment.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Admin tặng / gia hạn gói cho công ty (0đ), bắt buộc lý do — có audit. */
@Getter
@Setter
public class SubscriptionGrantRequest {

    @NotNull(message = "COMPANY_NOT_FOUND_FOR_SUBSCRIPTION")
    private Long companyId;

    @NotBlank(message = "SUBSCRIPTION_PLAN_NOT_FOUND")
    private String planCode;

    @NotNull(message = "SUBSCRIPTION_PERIOD_INVALID")
    @Min(value = 1, message = "SUBSCRIPTION_PERIOD_INVALID")
    @Max(value = 36, message = "SUBSCRIPTION_PERIOD_INVALID")
    private Integer months;

    @NotBlank(message = "SUBSCRIPTION_GRANT_REASON_REQUIRED")
    @Size(min = 10, max = 400, message = "SUBSCRIPTION_GRANT_REASON_REQUIRED")
    private String reason;
}

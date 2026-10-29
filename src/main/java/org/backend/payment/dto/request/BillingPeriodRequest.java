package org.backend.payment.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/** Admin tạo / sửa kỳ mua (số tháng + % giảm giá). */
@Getter
@Setter
public class BillingPeriodRequest {

    @NotNull(message = "SUBSCRIPTION_PERIOD_INVALID")
    @Min(value = 1, message = "SUBSCRIPTION_PERIOD_INVALID")
    @Max(value = 36, message = "SUBSCRIPTION_PERIOD_INVALID")
    private Integer months;

    @NotNull(message = "SUBSCRIPTION_PERIOD_INVALID")
    @Min(value = 0, message = "SUBSCRIPTION_PERIOD_INVALID")
    @Max(value = 90, message = "SUBSCRIPTION_PERIOD_INVALID")
    private Integer discountPercent;

    private Boolean active;
}

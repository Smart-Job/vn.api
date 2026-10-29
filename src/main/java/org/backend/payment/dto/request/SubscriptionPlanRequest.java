package org.backend.payment.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Admin tạo / sửa gói. Hạn mức để trống = không giới hạn. Sửa gói không ảnh hưởng các đăng ký đang chạy (snapshot). */
@Getter
@Setter
public class SubscriptionPlanRequest {

    @NotBlank(message = "SUBSCRIPTION_PLAN_INVALID")
    @Size(max = 30, message = "SUBSCRIPTION_PLAN_INVALID")
    @Pattern(regexp = "^[A-Za-z0-9_]+$", message = "SUBSCRIPTION_PLAN_INVALID")
    private String code;

    @NotBlank(message = "SUBSCRIPTION_PLAN_INVALID")
    @Size(max = 100, message = "SUBSCRIPTION_PLAN_INVALID")
    private String name;

    @Size(max = 2000, message = "SUBSCRIPTION_PLAN_INVALID")
    private String description;

    @NotNull(message = "SUBSCRIPTION_PLAN_INVALID")
    @Min(value = 0, message = "SUBSCRIPTION_PLAN_INVALID")
    private Long monthlyPrice;

    @Min(value = 0, message = "SUBSCRIPTION_PLAN_INVALID")
    private Integer postQuota;

    @Min(value = 0, message = "SUBSCRIPTION_PLAN_INVALID")
    private Integer featuredQuota;

    @NotNull(message = "SUBSCRIPTION_PLAN_INVALID")
    @Min(value = 1, message = "SUBSCRIPTION_PLAN_INVALID")
    @Max(value = 90, message = "SUBSCRIPTION_PLAN_INVALID")
    private Integer featuredDays;

    @Min(value = 0, message = "SUBSCRIPTION_PLAN_INVALID")
    private Integer interviewMinutes;

    @NotNull(message = "SUBSCRIPTION_PLAN_INVALID")
    @Min(value = 1, message = "SUBSCRIPTION_PLAN_INVALID")
    @Max(value = 365, message = "SUBSCRIPTION_PLAN_INVALID")
    private Integer postVisibleDays;

    @NotNull(message = "SUBSCRIPTION_PLAN_INVALID")
    @Min(value = 0, message = "SUBSCRIPTION_PLAN_INVALID")
    @Max(value = 100, message = "SUBSCRIPTION_PLAN_INVALID")
    private Integer listingPriority;

    @Size(max = 100, message = "SUBSCRIPTION_PLAN_INVALID")
    private String badgeLabel;

    private Integer sortOrder;

    private Boolean active;
}

package org.backend.payment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.payment.enums.PaymentGatewayType;

import java.util.Map;

/**
 * Mua / gia hạn / nâng cấp gói. Server tính lại báo giá lúc tạo đơn; {@code expectedAmount} khác số phải trả thì trả
 * 400 {@code PAYMENT_PRICE_CHANGED} kèm báo giá mới, không tạo đơn.
 */
@Getter
@Setter
public class CreatePaymentOrderRequest {

    @NotBlank(message = "SUBSCRIPTION_PLAN_NOT_FOUND")
    @Size(max = 30)
    private String planCode;

    @NotNull(message = "SUBSCRIPTION_PERIOD_NOT_FOUND")
    private Integer months;

    /** {@code amount} của {@code GET /subscription/quote}. */
    @NotNull(message = "PAYMENT_PRICE_CHANGED")
    private Long expectedAmount;

    /** Mặc định VNPAY; MOCK chỉ có ở môi trường cách ly. */
    private PaymentGatewayType gateway;

    /** VNBANK / VNPAYQR / INTCARD; bỏ trống để chọn ở trang VNPay. */
    @Size(max = 20)
    @Pattern(regexp = "^[A-Za-z0-9]*$", message = "COMMON_INVALID_FORMAT")
    private String bankCode;

    /** {@code {action, postId | applicationId}} — việc NTD đang làm dở khi hết lượt; FE tự làm tiếp sau khi thanh toán. */
    private Map<String, Object> returnContext;
}

package org.backend.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.payment.vnpay")
public class VnPayProperties {

    private String tmnCode;

    private String hashSecret;

    private String payUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";

    private String apiUrl = "https://sandbox.vnpayment.vn/merchant_webapi/api/transaction";

    /** Public URL của {@code GET /api/v1/payments/vnpay/return}. */
    private String returnUrl;

    private String version = "2.1.0";

    private String locale = "vn";

    private String orderType = "other";

    private Duration timeout = Duration.ofSeconds(10);

    /**
     * Xác nhận đơn từ Return URL (đã kiểm chữ ký, merchant, số tiền) như IPN. Mặc định tắt: Return chỉ điều hướng.
     * Bật khi chạy local — VNPay không gọi IPN được về localhost.
     */
    private boolean confirmFromReturn = false;

    public boolean isConfigured() {
        return StringUtils.hasText(tmnCode) && StringUtils.hasText(hashSecret) && StringUtils.hasText(returnUrl);
    }
}

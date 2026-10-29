package org.backend.payment.gateway.mock;

import lombok.RequiredArgsConstructor;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.gateway.PaymentGatewayClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Cổng giả lập cho dev / demo. Chỉ tồn tại khi bật {@code app.payment.mock.enabled} (mặc định tắt) — không bật
 * trên server có người dùng thật.
 */
@Component
@ConditionalOnProperty(name = "app.payment.mock.enabled", havingValue = "true")
@RequiredArgsConstructor
public class MockPaymentGatewayClient implements PaymentGatewayClient {
    private final PaymentProperties properties;

    @Override
    public PaymentGatewayType type() {
        return PaymentGatewayType.MOCK;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String createPaymentUrl(PaymentOrder order, String bankCode) {
        return properties.getMock().getPageUrl() + "?code=" + URLEncoder.encode(order.getCode(), StandardCharsets.UTF_8);
    }

    /** Đơn MOCK không có giao dịch thật ở đâu để hỏi lại; job chỉ xét hết hạn. */
    @Override
    public GatewayPaymentResult query(PaymentOrder order, String serverIp) {
        return GatewayPaymentResult.of(order.getCode(), GatewayResultType.NOT_FOUND, "mock");
    }
}

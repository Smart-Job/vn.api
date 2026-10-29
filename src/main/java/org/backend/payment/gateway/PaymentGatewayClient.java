package org.backend.payment.gateway;

import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.PaymentGatewayType;

/** Một cổng thanh toán. Thêm cổng mới (MoMo, PayOS…) là thêm một bean, phần xử lý kết quả dùng lại nguyên. */
public interface PaymentGatewayClient {

    PaymentGatewayType type();

    boolean isAvailable();

    /** URL đưa NTD sang trang thanh toán; ghi {@code gatewayCreateDate} vào đơn nếu cổng cần cho truy vấn sau này. */
    String createPaymentUrl(PaymentOrder order, String bankCode);

    /** Hỏi lại cổng trạng thái giao dịch. Không giữ khóa DB khi gọi. */
    GatewayPaymentResult query(PaymentOrder order, String serverIp);
}

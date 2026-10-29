package org.backend.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {

    private int orderExpireMinutes = 15;

    /** Đơn PENDING chưa yêu cầu huỷ tối đa cùng lúc cho một công ty. */
    private int maxPendingOrders = 3;

    /** Tổng số đơn mỗi công ty được tạo trong một giờ, mọi trạng thái. */
    private int maxOrdersPerHour = 10;

    /** Trang kết quả của FE; Return URL chuyển hướng về đây kèm {@code ?code=}. */
    private String resultUrl = "https://web.phhjob.click/employer/payment/result";

    /** Số tiền tối thiểu một đơn (giới hạn của VNPay); nâng cấp được bù trừ nhiều vẫn trả ít nhất mức này. */
    private long minOrderAmount = 10_000;

    /** Link trong email: trang "Gói dịch vụ" và chi tiết tin của NTD ({@code {id}} được thay bằng id tin). */
    private String subscriptionUrl = "https://web.phhjob.click/employer/subscription";

    private String postUrl = "https://web.phhjob.click/employer/posts/{id}";

    /** Email nhắc tin sắp hết hạn trước bao nhiêu ngày. */
    private int postExpiringNoticeDays = 3;

    /** Email nhắc gói sắp hết hạn trước bao nhiêu ngày. */
    private int subscriptionExpiringNoticeDays = 3;

    private Duration reconcileInterval = Duration.ofMinutes(5);

    /** Đơn PENDING phải tạo trước bao lâu mới được QueryDR. */
    private int queryAfterMinutes = 10;

    /** Thời gian chờ thêm sau {@code expires_at} trước khi kết luận EXPIRED. */
    private int expiryGraceMinutes = 15;

    /** Số lần QueryDR hợp lệ trả 91 (không thấy giao dịch) trước khi EXPIRED. */
    private int notFoundConfirmations = 2;

    private Mock mock = new Mock();

    private Featured featured = new Featured();

    private CallMinutes callMinutes = new CallMinutes();

    @Getter
    @Setter
    public static class Mock {
        private boolean enabled = false;
        /** Trang thanh toán giả lập của FE, nhận {@code ?code=}. */
        private String pageUrl = "https://web.phhjob.click/employer/payment/mock";
    }

    @Getter
    @Setter
    public static class Featured {
        private int searchSlots = 3;
        private int homeSlots = 8;
        private int candidateLimit = 200;
    }

    @Getter
    @Setter
    public static class CallMinutes {
        /** Phiên gọi ngắn hơn ngưỡng này không tính phút (thử mic/camera). */
        private int minBillableSeconds = 60;
        /** Quá thời gian này mà quyết toán vẫn lỗi thì cảnh báo admin. */
        private int settlementRetryHours = 24;
    }
}

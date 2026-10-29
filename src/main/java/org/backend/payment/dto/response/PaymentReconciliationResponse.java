package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** Đối soát: mỗi danh sách là các bản ghi lệch cần admin xem; {@code clean} khi tất cả rỗng. */
@Getter
@Builder
public class PaymentReconciliationResponse {
    /** Mã đơn mua gói đã SUCCESS nhưng chưa kích hoạt đăng ký. */
    private List<String> successOrdersWithoutSubscription;
    /** Id {@code post_publications} không có lượt dùng POST_PUBLISH. */
    private List<Long> publicationsWithoutUsage;
    /** Id {@code post_featured_periods} không có lượt dùng FEATURED. */
    private List<Long> featuredWithoutUsage;
    /** Id {@code interview_call_billings} có số phút đã trừ khác tổng lượt dùng phút. */
    private List<Long> minuteUsageMismatch;
    /** Id đăng ký ACTIVE đã quá hạn hơn 1 giờ mà job chưa chuyển EXPIRED. */
    private List<Long> activeButExpired;

    public boolean isClean() {
        return successOrdersWithoutSubscription.isEmpty() && publicationsWithoutUsage.isEmpty()
                && featuredWithoutUsage.isEmpty() && minuteUsageMismatch.isEmpty() && activeButExpired.isEmpty();
    }
}

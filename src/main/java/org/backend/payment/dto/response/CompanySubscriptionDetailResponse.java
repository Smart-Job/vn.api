package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** Admin xem một công ty: gói hiện tại + hạn mức chu kỳ và lịch sử đăng ký. */
@Getter
@Builder
public class CompanySubscriptionDetailResponse {
    private SubscriptionOverviewResponse current;
    private List<CompanySubscriptionResponse> history;
}

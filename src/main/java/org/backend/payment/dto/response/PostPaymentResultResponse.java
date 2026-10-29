package org.backend.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;

/** Kết quả đẩy nổi bật: khoảng nổi bật và số lượt nổi bật đã dùng trong chu kỳ ({@code featuredLimit = null}: không giới hạn). */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PostPaymentResultResponse {
    private Long postId;
    private String planCode;
    private Instant startsAt;
    private Instant endsAt;
    private Instant paidUntil;
    private Instant featuredUntil;
    private Integer featuredLimit;
    private Long featuredUsed;
    private Instant resetAt;
}

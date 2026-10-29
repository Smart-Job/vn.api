package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Getter
@Builder
public class PostStatsResponse {
    private Long postId;
    private Instant featuredUntil;
    private List<Day> days;
    /** Trung bình mỗi ngày trong thời gian nổi bật; null nếu chưa từng nổi bật. */
    private Average featuredAverage;
    /** Trung bình mỗi ngày ngoài thời gian nổi bật. */
    private Average normalAverage;

    public record Day(LocalDate date, long featuredImpressions, long detailViews, long applications, boolean featured) {
    }

    public record Average(int days, double featuredImpressions, double detailViews, double applications) {
    }
}

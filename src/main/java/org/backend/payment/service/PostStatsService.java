package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.application.repository.ApplicationRepository;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ForbiddenException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.payment.config.PaymentClockConfig;
import org.backend.payment.dto.response.PostStatsResponse;
import org.backend.payment.entity.PostDailyStat;
import org.backend.payment.entity.PostFeaturedPeriod;
import org.backend.payment.repository.PostDailyStatRepository;
import org.backend.payment.repository.PostFeaturedPeriodRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.repository.EmployerPostRepository;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * "Hiệu quả tin" (payment-feature-flows.md §3.6): lượt hiển thị ở khối nổi bật, lượt xem chi tiết, hồ sơ theo ngày —
 * để NTD thấy nổi bật mang lại gì. Ghi số đếm bất đồng bộ, lỗi chỉ log.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostStatsService {
    private final PostDailyStatRepository statRepository;
    private final ApplicationRepository applicationRepository;
    private final EmployerPostRepository postRepository;
    private final PostFeaturedPeriodRepository featuredRepository;
    private final PaymentAccess access;
    private final Clock clock;

    @Async
    public void recordImpressions(Collection<Long> postIds) {
        if (postIds == null || postIds.isEmpty()) return;
        try {
            LocalDate today = today();
            postIds.forEach(postId -> statRepository.incrementFeaturedImpressions(postId, today));
        } catch (RuntimeException exception) {
            log.warn("Cannot record featured impressions: {}", exception.getMessage());
        }
    }

    @Async
    public void recordView(Long postId) {
        try {
            statRepository.incrementDetailViews(postId, today());
        } catch (RuntimeException exception) {
            log.warn("Cannot record post view {}: {}", postId, exception.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public PostStatsResponse stats(Long postId) {
        PaymentAccess.Actor actor = access.currentEmployer();
        EmployerPost post = postRepository.findById(postId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        if (post.getCompany() == null || !Objects.equals(post.getCompany().getId(), actor.companyId())) {
            throw new ForbiddenException(ErrorMessage.EMPLOYER_POST_ACCESS_DENIED);
        }
        return compute(post);
    }

    /** Không kiểm quyền — dùng cho email hết nổi bật. */
    @Transactional(readOnly = true)
    public PostStatsResponse compute(EmployerPost post) {
        Long postId = post.getId();
        Map<LocalDate, PostStatsResponse.Day> days = new LinkedHashMap<>();
        for (PostDailyStat stat : statRepository.findByPostIdOrderByStatDateAsc(postId)) {
            days.put(stat.getStatDate(), new PostStatsResponse.Day(stat.getStatDate(), stat.getFeaturedImpressions(),
                    stat.getDetailViews(), 0, false));
        }
        for (ApplicationRepository.DailyApplications row : applicationRepository.countDailyByPost(postId)) {
            LocalDate date = LocalDate.parse(row.getDay());
            PostStatsResponse.Day day = days.getOrDefault(date, new PostStatsResponse.Day(date, 0, 0, 0, false));
            days.put(date, new PostStatsResponse.Day(date, day.featuredImpressions(), day.detailViews(), row.getApplications(), false));
        }
        List<PostFeaturedPeriod> periods = featuredRepository.findByPostIdOrderByStartsAtAsc(postId);
        List<PostStatsResponse.Day> result = new ArrayList<>();
        double[] featured = new double[3];
        double[] normal = new double[3];
        int featuredDays = 0;
        int normalDays = 0;
        for (PostStatsResponse.Day day : days.values().stream().sorted((a, b) -> a.date().compareTo(b.date())).toList()) {
            boolean inFeatured = periods.stream().anyMatch(period -> {
                LocalDate start = period.getStartsAt().atZone(PaymentClockConfig.VIETNAM).toLocalDate();
                LocalDate end = period.getEndsAt().atZone(PaymentClockConfig.VIETNAM).toLocalDate();
                return !day.date().isBefore(start) && !day.date().isAfter(end);
            });
            double[] bucket = inFeatured ? featured : normal;
            bucket[0] += day.featuredImpressions();
            bucket[1] += day.detailViews();
            bucket[2] += day.applications();
            if (inFeatured) featuredDays++;
            else normalDays++;
            result.add(new PostStatsResponse.Day(day.date(), day.featuredImpressions(), day.detailViews(), day.applications(), inFeatured));
        }
        return PostStatsResponse.builder().postId(postId).featuredUntil(post.getFeaturedUntil()).days(result)
                .featuredAverage(average(featured, featuredDays)).normalAverage(average(normal, normalDays)).build();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(PaymentClockConfig.VIETNAM));
    }

    private static PostStatsResponse.Average average(double[] totals, int days) {
        if (days == 0) return null;
        return new PostStatsResponse.Average(days, round(totals[0] / days), round(totals[1] / days), round(totals[2] / days));
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}

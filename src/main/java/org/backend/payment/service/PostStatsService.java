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
import java.util.Comparator;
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
        Map<LocalDate, PostStatsResponse.Day> dailyStats = new LinkedHashMap<>();

        for (PostDailyStat stat : statRepository.findByPostIdOrderByStatDateAsc(postId)) {
            PostStatsResponse.Day day = new PostStatsResponse.Day(
                    stat.getStatDate(), stat.getFeaturedImpressions(), stat.getDetailViews(), 0, false);
            dailyStats.put(stat.getStatDate(), day);
        }

        for (ApplicationRepository.DailyApplications row : applicationRepository.countDailyByPost(postId)) {
            LocalDate date = LocalDate.parse(row.getDay());
            PostStatsResponse.Day existingDay = dailyStats.get(date);
            long featuredImpressions = 0;
            long detailViews = 0;
            if (existingDay != null) {
                featuredImpressions = existingDay.featuredImpressions();
                detailViews = existingDay.detailViews();
            }

            PostStatsResponse.Day day = new PostStatsResponse.Day(
                    date, featuredImpressions, detailViews, row.getApplications(), false);
            dailyStats.put(date, day);
        }

        List<PostFeaturedPeriod> featuredPeriods = featuredRepository.findByPostIdOrderByStartsAtAsc(postId);
        List<PostStatsResponse.Day> sortedDays = new ArrayList<>(dailyStats.values());
        sortedDays.sort(Comparator.comparing(PostStatsResponse.Day::date));

        List<PostStatsResponse.Day> result = new ArrayList<>(sortedDays.size());
        List<PostStatsResponse.Day> featuredDays = new ArrayList<>();
        List<PostStatsResponse.Day> normalDays = new ArrayList<>();
        for (PostStatsResponse.Day day : sortedDays) {
            boolean featured = isFeaturedDay(day.date(), featuredPeriods);
            PostStatsResponse.Day classifiedDay = new PostStatsResponse.Day(
                    day.date(), day.featuredImpressions(), day.detailViews(), day.applications(), featured);
            result.add(classifiedDay);

            if (featured) {
                featuredDays.add(classifiedDay);
            } else {
                normalDays.add(classifiedDay);
            }
        }

        PostStatsResponse.Average featuredAverage = average(featuredDays);
        PostStatsResponse.Average normalAverage = average(normalDays);
        return PostStatsResponse.builder()
                .postId(postId)
                .featuredUntil(post.getFeaturedUntil())
                .days(result)
                .featuredAverage(featuredAverage)
                .normalAverage(normalAverage)
                .build();
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(PaymentClockConfig.VIETNAM));
    }

    private static boolean isFeaturedDay(LocalDate date, List<PostFeaturedPeriod> periods) {
        for (PostFeaturedPeriod period : periods) {
            LocalDate startDate = period.getStartsAt().atZone(PaymentClockConfig.VIETNAM).toLocalDate();
            LocalDate endDate = period.getEndsAt().atZone(PaymentClockConfig.VIETNAM).toLocalDate();
            if (!date.isBefore(startDate) && !date.isAfter(endDate)) {
                return true;
            }
        }
        return false;
    }

    private static PostStatsResponse.Average average(List<PostStatsResponse.Day> days) {
        if (days.isEmpty()) return null;

        double totalFeaturedImpressions = 0;
        double totalDetailViews = 0;
        double totalApplications = 0;
        for (PostStatsResponse.Day day : days) {
            totalFeaturedImpressions += day.featuredImpressions();
            totalDetailViews += day.detailViews();
            totalApplications += day.applications();
        }

        int dayCount = days.size();
        return new PostStatsResponse.Average(
                dayCount,
                round(totalFeaturedImpressions / dayCount),
                round(totalDetailViews / dayCount),
                round(totalApplications / dayCount));
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }
}

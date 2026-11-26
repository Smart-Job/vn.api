package org.backend.dashboard;

import org.backend.common.exception.BadRequestException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Calendar dates are inclusive in the API; SQL always uses [fromInclusive, toExclusive). */
public record DashboardPeriod(LocalDate from, LocalDate to, GroupBy groupBy) {
    public static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int DEFAULT_RANGE_DAYS = 30;
    private static final int MAX_RANGE_DAYS = 366;

    public enum GroupBy {
        DAY, MONTH
    }

    public static DashboardPeriod resolve(LocalDate from, LocalDate to, GroupBy groupBy, Instant now) {
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate end = to == null ? today : to;
        LocalDate start = from == null ? end.minusDays(DEFAULT_RANGE_DAYS - 1) : from;
        if (start.isAfter(end) || end.isAfter(today) || ChronoUnit.DAYS.between(start, end) >= MAX_RANGE_DAYS) {
            throw new BadRequestException("Choose an ordered date range of at most 366 days, ending no later than today in Vietnam");
        }
        return new DashboardPeriod(start, end, groupBy == null ? GroupBy.DAY : groupBy);
    }

    public Instant fromInclusive() {
        return from.atStartOfDay(ZONE).toInstant();
    }

    public Instant toExclusive() {
        return to.plusDays(1).atStartOfDay(ZONE).toInstant();
    }

    public String zoneId() {
        return ZONE.getId();
    }

    public LocalDate bucketStart(LocalDate day) {
        return groupBy == GroupBy.MONTH ? day.withDayOfMonth(1) : day;
    }

    public List<DashboardResponse.TrendPoint> series(Map<LocalDate, Long> counts) {
        List<DashboardResponse.TrendPoint> result = new ArrayList<>();
        LocalDate endExclusive = to.plusDays(1);
        LocalDate bucket = bucketStart(from);
        while (bucket.isBefore(endExclusive)) {
            LocalDate nextBucket = groupBy == GroupBy.MONTH ? bucket.plusMonths(1) : bucket.plusDays(1);
            // Monthly buckets may extend beyond the date range selected on the dashboard.
            LocalDate displayedStart = bucket.isBefore(from) ? from : bucket;
            LocalDate displayedEndExclusive = nextBucket.isAfter(endExclusive) ? endExclusive : nextBucket;
            long count = counts.getOrDefault(bucket, 0L);
            result.add(new DashboardResponse.TrendPoint(displayedStart, displayedEndExclusive, count));
            bucket = nextBucket;
        }
        return List.copyOf(result);
    }
}

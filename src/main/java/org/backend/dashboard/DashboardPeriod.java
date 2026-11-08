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
    public enum GroupBy { DAY, MONTH }

    public static DashboardPeriod resolve(LocalDate from, LocalDate to, GroupBy groupBy, Instant now) {
        LocalDate today = now.atZone(ZONE).toLocalDate();
        LocalDate end = to == null ? today : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isAfter(end) || end.isAfter(today) || ChronoUnit.DAYS.between(start, end) >= 366) {
            throw new BadRequestException("Choose an ordered date range of at most 366 days, ending no later than today in Vietnam");
        }
        return new DashboardPeriod(start, end, groupBy == null ? GroupBy.DAY : groupBy);
    }

    public Instant fromInclusive() { return from.atStartOfDay(ZONE).toInstant(); }
    public Instant toExclusive() { return to.plusDays(1).atStartOfDay(ZONE).toInstant(); }
    public String zoneId() { return ZONE.getId(); }

    public LocalDate bucketStart(LocalDate day) {
        return groupBy == GroupBy.MONTH ? day.withDayOfMonth(1) : day;
    }

    public List<DashboardResponse.TrendPoint> series(Map<LocalDate, Long> counts) {
        List<DashboardResponse.TrendPoint> result = new ArrayList<>();
        LocalDate end = to.plusDays(1);
        LocalDate cursor = groupBy == GroupBy.MONTH ? from.withDayOfMonth(1) : from;
        while (cursor.isBefore(end)) {
            LocalDate next = groupBy == GroupBy.MONTH ? cursor.plusMonths(1) : cursor.plusDays(1);
            result.add(new DashboardResponse.TrendPoint(cursor.isBefore(from) ? from : cursor,
                    next.isAfter(end) ? end : next, counts.getOrDefault(cursor, 0L)));
            cursor = next;
        }
        return List.copyOf(result);
    }
}

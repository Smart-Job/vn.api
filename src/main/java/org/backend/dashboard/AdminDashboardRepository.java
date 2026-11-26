package org.backend.dashboard;

import org.backend.application.enums.ApplicationStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.enums.PostStatus;
import org.backend.post.service.PostAdditionalSql;
import org.backend.user.enums.UserRole;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Only SELECTs against existing tables. SQL identifiers come exclusively from this class. */
@Repository
public class AdminDashboardRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public AdminDashboardRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public enum Resource {
        ACCOUNTS("users b"), COMPANIES("companies b"),
        POSTS("employer_posts b JOIN companies c ON c.id=b.company_id AND NOT c.is_deleted"),
        APPLICATIONS("applications b");
        private final String source;
        Resource(String source) { this.source = source; }
    }

    static final String PENDING_COMPANIES = """
            FROM company_verification_requests r JOIN companies c ON c.id=r.company_id
            WHERE NOT r.is_deleted AND NOT c.is_deleted AND r.status='PENDING'
            """;
    static final String POST_REVIEWS = " FROM (" + PostAdditionalSql.PROJECTION + ") r "
            + "JOIN employer_posts p ON p.id=r.id JOIN companies c ON c.id=p.company_id AND NOT c.is_deleted ";

    private record Count(String key, long total, long newCount) { }

    private record AccountCounts(UserRole role, long total, long newCount, long locked, long unverified) {
    }

    public DashboardResponse.Accounts accounts(DashboardPeriod period) {
        Map<UserRole, Long> totalsByRole = zeros(UserRole.class);
        Map<UserRole, Long> newAccountsByRole = zeros(UserRole.class);
        List<AccountCounts> counts = jdbc.query("""
                SELECT b.role, count(*) AS total,
                  count(*) FILTER(WHERE b.created_at >= :from AND b.created_at < :to) AS new_count,
                  count(*) FILTER(WHERE NOT b.active) AS locked_count,
                  count(*) FILTER(WHERE NOT b.email_verified) AS unverified_count
                FROM users b WHERE NOT b.is_deleted GROUP BY b.role
                """, params(period), (row, rowNumber) -> new AccountCounts(
                UserRole.valueOf(row.getString("role")), row.getLong("total"), row.getLong("new_count"),
                row.getLong("locked_count"), row.getLong("unverified_count")));

        long lockedAccounts = 0;
        long unverifiedAccounts = 0;
        for (AccountCounts count : counts) {
            totalsByRole.put(count.role(), count.total());
            newAccountsByRole.put(count.role(), count.newCount());
            lockedAccounts += count.locked();
            unverifiedAccounts += count.unverified();
        }
        return new DashboardResponse.Accounts(sum(totalsByRole), totalsByRole, lockedAccounts, unverifiedAccounts,
                sum(newAccountsByRole), newAccountsByRole);
    }

    public DashboardResponse.Companies companies(DashboardPeriod period, int limit) {
        var totals = zeros(CompanyVerificationStatus.class);
        long newCount = 0;
        for (var row : counts(Resource.COMPANIES, "verification_status", period)) {
            totals.put(CompanyVerificationStatus.valueOf(row.key()), row.total());
            newCount += row.newCount();
        }
        long pending = jdbc.queryForObject("SELECT count(*) " + PENDING_COMPANIES, Map.of(), Long.class);
        var oldest = jdbc.query("""
                SELECT r.id, r.company_id, c.name, r.submitted_at
                """ + PENDING_COMPANIES + " ORDER BY r.submitted_at ASC NULLS LAST, r.id ASC LIMIT :limit",
                Map.of("limit", limit), (rs, row) -> new DashboardResponse.PendingCompanyRequest(
                        rs.getLong("id"), rs.getLong("company_id"), rs.getString("name"),
                        instant(rs.getTimestamp("submitted_at")), "/api/v1/admin/company-verification-requests/" + rs.getLong("id")));
        return new DashboardResponse.Companies(sum(totals), totals, newCount, pending, oldest);
    }

    public DashboardResponse.Posts posts(DashboardPeriod period, int limit, long visibleNow, long visibleHighRiskNow) {
        var totals = zeros(PostStatus.class);
        long newCount = 0;
        for (var row : counts(Resource.POSTS, "status", period)) {
            totals.put(PostStatus.valueOf(row.key()), row.total());
            newCount += row.newCount();
        }
        var moderation = zeros(PostModerationStatus.class);
        jdbc.query("SELECT r.moderation_status, count(*) AS total " + POST_REVIEWS + " GROUP BY r.moderation_status",
                Map.of(), rs -> {
                    moderation.put(PostModerationStatus.valueOf(rs.getString("moderation_status")), rs.getLong("total"));
                });
        var oldest = jdbc.query("""
                SELECT p.id, p.title, p.company_id, c.name, p.created_at
                """ + POST_REVIEWS + " WHERE r.moderation_status='PENDING' ORDER BY p.created_at ASC NULLS LAST, p.id ASC LIMIT :limit",
                Map.of("limit", limit), (rs, row) -> new DashboardResponse.PendingPost(
                        rs.getLong("id"), rs.getString("title"), rs.getLong("company_id"), rs.getString("name"),
                        instant(rs.getTimestamp("created_at")), "/api/v1/admin/posts/" + rs.getLong("id")));
        return new DashboardResponse.Posts(sum(totals), totals, newCount, visibleNow, moderation,
                moderation.get(PostModerationStatus.PENDING), oldest,
                moderation.get(PostModerationStatus.HIDDEN)+moderation.get(PostModerationStatus.REJECTED),
                moderation.get(PostModerationStatus.REJECTED), visibleHighRiskNow);
    }

    public DashboardResponse.Applications applications(DashboardPeriod period) {
        var totals = zeros(ApplicationStatus.class);
        var cohort = zeros(ApplicationStatus.class);
        for (var row : counts(Resource.APPLICATIONS, "status", period)) {
            var status = ApplicationStatus.valueOf(row.key());
            totals.put(status, row.total());
            cohort.put(status, row.newCount());
        }
        return new DashboardResponse.Applications(sum(totals), totals, sum(cohort), cohort);
    }

    public Map<LocalDate, Long> trend(Resource resource, DashboardPeriod period) {
        Map<LocalDate, Long> result = new LinkedHashMap<>();
        var parameters = params(period).addValue("unit", period.groupBy() == DashboardPeriod.GroupBy.MONTH ? "month" : "day")
                .addValue("zone", period.zoneId());
        jdbc.query(trendSql(resource), parameters, rs -> {
            result.put(rs.getObject("bucket", LocalDate.class), rs.getLong("total"));
        });
        return result;
    }

    static String trendSql(Resource resource) {
        return "SELECT CAST(date_trunc(:unit, b.created_at AT TIME ZONE :zone) AS date) AS bucket, count(*) AS total FROM "
                + resource.source + " WHERE NOT b.is_deleted AND b.created_at >= :from AND b.created_at < :to GROUP BY 1 ORDER BY 1";
    }

    private List<Count> counts(Resource resource, String dimension, DashboardPeriod period) {
        return jdbc.query("SELECT b." + dimension + " AS key, count(*) AS total, "
                        + "count(*) FILTER(WHERE b.created_at >= :from AND b.created_at < :to) AS new_count FROM "
                        + resource.source + " WHERE NOT b.is_deleted GROUP BY b." + dimension,
                params(period), (rs, row) -> new Count(rs.getString("key"), rs.getLong("total"), rs.getLong("new_count")));
    }

    static MapSqlParameterSource params(DashboardPeriod period) {
        return new MapSqlParameterSource("from", Timestamp.from(period.fromInclusive()))
                .addValue("to", Timestamp.from(period.toExclusive()));
    }
    private static Instant instant(Timestamp timestamp) { return timestamp == null ? null : timestamp.toInstant(); }
    private static <E extends Enum<E>> Map<E, Long> zeros(Class<E> type) {
        Map<E, Long> result = new EnumMap<>(type);
        for (E value : type.getEnumConstants()) result.put(value, 0L);
        return result;
    }
    private static long sum(Map<?, Long> counts) { return counts.values().stream().mapToLong(Long::longValue).sum(); }
}

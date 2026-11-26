package org.backend.dashboard;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import org.backend.application.enums.ApplicationStatus;
import org.backend.common.response.PageResponse;
import org.backend.interview.enums.InterviewStatus;
import org.backend.post.dto.response.RecruitmentRoundResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.RecruitmentRound;
import org.backend.post.enums.PostStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EmployerDashboardReadRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public EmployerDashboardReadRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // Scope agrees with the existing employer application/interview APIs.
    private static final String POSTS = """
            FROM employer_posts p JOIN companies c ON c.id=p.company_id
            WHERE NOT p.is_deleted AND NOT c.is_deleted
              AND p.company_id=:companyId AND p.employer_id=:employerId
            """;
    private static final String APPLICATIONS = """
            FROM applications a JOIN employer_posts p ON p.id=a.post_id JOIN companies c ON c.id=p.company_id
            WHERE NOT a.is_deleted AND NOT p.is_deleted AND NOT c.is_deleted
              AND p.company_id=:companyId AND p.employer_id=:employerId
            """;
    private static final String INTERVIEWS = """
            FROM interviews i JOIN applications a ON a.id=i.application_id
            JOIN employer_posts p ON p.id=a.post_id JOIN companies c ON c.id=p.company_id
            WHERE NOT i.is_deleted AND NOT a.is_deleted AND NOT p.is_deleted AND NOT c.is_deleted
              AND p.company_id=:companyId AND p.employer_id=:employerId AND i.employer_id=:employerId
              AND i.scheduled_at>=:now AND i.status IN ('SCHEDULED','CONFIRMED','RESCHEDULE_REQUESTED')
            """;
    // Same publication conditions as the existing post policy, plus the paid visibility deadline.
    private static final String PUBLIC = """
            AND p.status='ACTIVE' AND c.verification_status='VERIFIED'
            AND (p.active_date IS NULL OR p.active_date<=:now)
            AND (p.expire_date IS NULL OR p.expire_date>:now)
            AND (p.paid_until IS NULL OR p.paid_until>:now)
            AND NOT EXISTS (
                SELECT 1 FROM post_moderation_reviews m WHERE m.post_id=p.id
                  AND m.new_status IN ('HIDDEN','REJECTED')
                  AND NOT EXISTS (SELECT 1 FROM post_moderation_reviews n WHERE n.post_id=m.post_id AND n.id>m.id))
            """;
    private static final String EXPIRING = PUBLIC + """
            AND LEAST(p.expire_date,p.paid_until)<=:expiresBefore
            AND COALESCE((SELECT count(*) FROM applications a WHERE a.post_id=p.id AND NOT a.is_deleted
                AND a.recruitment_round=p.recruitment_round AND a.status='HIRED'),0)<p.positions
            """;

    public MapSqlParameterSource scope(long companyId, long employerId) {
        return new MapSqlParameterSource().addValue("companyId", companyId).addValue("employerId", employerId);
    }

    public boolean ownsPost(long companyId, long employerId, long postId) {
        return count("SELECT count(*) " + POSTS + " AND p.id=:postId",
                scope(companyId,employerId).addValue("postId",postId))>0;
    }

    public boolean hasRound(long postId, int number) {
        return count("SELECT count(*) FROM post_recruitment_rounds WHERE post_id=:postId AND round_number=:round",
                new MapSqlParameterSource().addValue("postId",postId).addValue("round",number))>0;
    }

    public EmployerDashboardDetails.Tasks tasks(long companyId, long employerId, Instant now, Instant expiresBefore, int limit) {
        MapSqlParameterSource parameters = scope(companyId, employerId)
                .addValue("now", Timestamp.from(now))
                .addValue("expiresBefore", Timestamp.from(expiresBefore))
                .addValue("limit", limit);
        long newApplicationCount = count("SELECT count(*) " + APPLICATIONS + " AND a.status='APPLIED'", parameters);
        long upcomingInterviewCount = count("SELECT count(*) " + INTERVIEWS, parameters);
        long expiringPostCount = count("SELECT count(*) " + POSTS + EXPIRING, parameters);
        List<EmployerDashboardDetails.NewApplication> recentApplications = jdbc.query("""
                SELECT a.id,p.id AS post_id,p.title,a.recruitment_round,a.full_name,a.created_at,a.status
                """ + APPLICATIONS + " AND a.status='APPLIED' ORDER BY a.created_at DESC,a.id DESC LIMIT :limit",
                parameters, (rs, rowNumber) -> new EmployerDashboardDetails.NewApplication(rs.getLong("id"), rs.getLong("post_id"),
                        rs.getString("title"),rs.getInt("recruitment_round"),rs.getString("full_name"),
                        instant(rs,"created_at"),ApplicationStatus.valueOf(rs.getString("status"))));
        List<EmployerDashboardDetails.UpcomingInterview> upcomingInterviews = jdbc.query("""
                SELECT i.id,a.id AS application_id,p.id AS post_id,p.title,a.recruitment_round,
                       i.round_no,a.full_name,i.scheduled_at,i.ends_at,i.status
                """ + INTERVIEWS + " ORDER BY i.scheduled_at,i.id LIMIT :limit",
                parameters, (rs, rowNumber) -> new EmployerDashboardDetails.UpcomingInterview(rs.getLong("id"), rs.getLong("application_id"),
                        rs.getLong("post_id"),rs.getString("title"),rs.getInt("recruitment_round"),rs.getInt("round_no"),
                        rs.getString("full_name"),instant(rs,"scheduled_at"),instant(rs,"ends_at"),
                        InterviewStatus.valueOf(rs.getString("status"))));
        List<EmployerDashboardDetails.ExpiringPost> expiringPosts = jdbc.query("""
                SELECT p.id,p.title,p.recruitment_round,LEAST(p.expire_date,p.paid_until) AS expires_at
                """ + POSTS + EXPIRING + " ORDER BY expires_at,p.id LIMIT :limit",
                parameters, (rs, rowNumber) -> new EmployerDashboardDetails.ExpiringPost(rs.getLong("id"), rs.getString("title"),
                        rs.getInt("recruitment_round"),instant(rs,"expires_at")));
        return new EmployerDashboardDetails.Tasks(
                now, companyId, newApplicationCount, upcomingInterviewCount, expiringPostCount, 7,
                recentApplications, upcomingInterviews, expiringPosts);
    }

    public EmployerDashboardDetails.Applications applications(long companyId, long employerId, Long postId,
            Integer round, DashboardPeriod period, Instant now) {
        String timeUnit = period.groupBy() == DashboardPeriod.GroupBy.MONTH ? "month" : "day";
        MapSqlParameterSource parameters = scope(companyId, employerId)
                .addValue("postId", postId)
                .addValue("round", round)
                .addValue("from", Timestamp.from(period.fromInclusive()))
                .addValue("to", Timestamp.from(period.toExclusive()))
                .addValue("zone", period.zoneId())
                .addValue("unit", timeUnit);
        String postFilter = postId == null ? "" : " AND p.id=:postId";
        String roundFilter = round == null ? "" : " AND a.recruitment_round=:round";
        String dateFilter = " AND a.created_at>=:from AND a.created_at<:to";
        Map<LocalDate, Long> countsByDate = new LinkedHashMap<>();
        jdbc.query("""
                SELECT CAST(date_trunc(:unit,a.created_at AT TIME ZONE :zone) AS date) AS bucket,count(*) AS total
                """ + APPLICATIONS + postFilter + roundFilter + dateFilter + " GROUP BY 1 ORDER BY 1", parameters, row -> {
                    countsByDate.put(row.getObject("bucket", LocalDate.class), row.getLong("total"));
                });
        long totalApplications = countsByDate.values().stream().mapToLong(Long::longValue).sum();
        return new EmployerDashboardDetails.Applications(now, companyId, postId, round,
                DashboardResponse.Period.from(period), totalApplications, period.series(countsByDate));
    }

    public PageResponse<EmployerDashboardDetails.Performance> performance(long companyId, long employerId,
            Long postId, Integer round, int page, int size, Instant now) {
        long offset = (long) page * size;
        MapSqlParameterSource parameters = scope(companyId, employerId)
                .addValue("postId", postId)
                .addValue("round", round)
                .addValue("now", Timestamp.from(now))
                .addValue("size", size)
                .addValue("offset", offset);
        String postFilter = postId == null ? "" : " AND p.id=:postId";
        long totalPosts = count("SELECT count(*) " + POSTS + postFilter, parameters);
        // Page the posts before joining each selected post to a recruitment round and its applications.
        List<EmployerDashboardDetails.Performance> rows = jdbc.query("""
                SELECT p.id,p.title,p.status,p.positions AS post_positions,p.recruitment_round,
                       p.expire_date,p.paid_until,r.round_number,r.opened_at,r.closed_at,r.close_reason,
                       r.positions,r.legacy,s.applications,s.hired,
                       LEAST(p.expire_date,p.paid_until) AS expires_at,
                       EXISTS(SELECT 1
                 """ + POSTS + PUBLIC + """
                       AND p.id=chosen.id) AS publicly_open
                FROM (SELECT p.id
                 """ + POSTS + postFilter + """
                      ORDER BY p.last_modified_at DESC NULLS LAST,p.id DESC LIMIT :size OFFSET :offset) chosen
                JOIN employer_posts p ON p.id=chosen.id
                LEFT JOIN post_recruitment_rounds r ON r.post_id=p.id AND r.round_number=COALESCE(:round,p.recruitment_round)
                LEFT JOIN LATERAL (
                    SELECT count(*) AS applications,count(*) FILTER(WHERE a.status='HIRED') AS hired
                    FROM applications a WHERE a.post_id=p.id AND NOT a.is_deleted AND a.recruitment_round=r.round_number
                ) s ON TRUE ORDER BY p.last_modified_at DESC NULLS LAST,p.id DESC
                 """, parameters, (row, rowNumber) -> mapPerformance(row, now));
        int totalPages = (int) ((totalPosts + size - 1) / size);
        return PageResponse.<EmployerDashboardDetails.Performance>builder()
                .items(rows)
                .page(page)
                .size(size)
                .totalItems(totalPosts)
                .totalPages(totalPages)
                .first(page == 0)
                .last(offset + size >= totalPosts)
                .build();
    }

    private EmployerDashboardDetails.Performance mapPerformance(ResultSet row, Instant now) throws SQLException {
        // Reuse the regular round response rules for deciding whether this round is current.
        EmployerPost post = EmployerPost.builder()
                .id(row.getLong("id"))
                .status(PostStatus.valueOf(row.getString("status")))
                .positions(row.getInt("post_positions"))
                .recruitmentRound(row.getInt("recruitment_round"))
                .expireDate(instant(row, "expire_date"))
                .paidUntil(instant(row, "paid_until"))
                .build();
        Integer roundNumber = (Integer) row.getObject("round_number");
        RecruitmentRoundResponse round = null;
        if (roundNumber != null) {
            RecruitmentRound selectedRound = RecruitmentRound.builder()
                    .number(roundNumber)
                    .openedAt(instant(row, "opened_at"))
                    .closedAt(instant(row, "closed_at"))
                    .closeReason(row.getString("close_reason"))
                    .positions(row.getInt("positions"))
                    .legacy(row.getBoolean("legacy"))
                    .build();
            round = RecruitmentRoundResponse.from(selectedRound, post, now);
        }
        long hired = row.getLong("hired");
        int remainingPositions = round == null ? 0 : (int) Math.max(0, (long) round.getPositions() - hired);
        boolean currentRound = round != null && round.isCurrent();
        boolean acceptingApplications = currentRound && round.getClosedAt() == null
                && remainingPositions > 0 && row.getBoolean("publicly_open");
        return new EmployerDashboardDetails.Performance(
                post.getId(), row.getString("title"), post.getStatus(), round,
                row.getLong("applications"), hired, remainingPositions, acceptingApplications,
                currentRound ? instant(row, "expires_at") : null);
    }

    private long count(String sql, MapSqlParameterSource args) {
        return jdbc.queryForObject(sql,args,Long.class);
    }
    private static Instant instant(ResultSet rs,String column) throws SQLException {
        var value=rs.getTimestamp(column);
        return value==null?null:value.toInstant();
    }
}

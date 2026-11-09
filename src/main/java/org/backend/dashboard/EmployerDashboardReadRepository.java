package org.backend.dashboard;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import lombok.RequiredArgsConstructor;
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
@RequiredArgsConstructor
public class EmployerDashboardReadRepository {
    private final NamedParameterJdbcTemplate jdbc;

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
        var args=scope(companyId,employerId).addValue("now",Timestamp.from(now))
                .addValue("expiresBefore",Timestamp.from(expiresBefore)).addValue("limit",limit);
        long newApplications=count("SELECT count(*) " + APPLICATIONS + " AND a.status='APPLIED'",args);
        long interviews=count("SELECT count(*) " + INTERVIEWS,args);
        long expiring=count("SELECT count(*) " + POSTS + EXPIRING,args);
        var recent=jdbc.query("""
                SELECT a.id,p.id AS post_id,p.title,a.recruitment_round,a.full_name,a.created_at,a.status
                """ + APPLICATIONS + " AND a.status='APPLIED' ORDER BY a.created_at DESC,a.id DESC LIMIT :limit",
                args,(rs,n)->new EmployerDashboardDetails.NewApplication(rs.getLong("id"),rs.getLong("post_id"),
                        rs.getString("title"),rs.getInt("recruitment_round"),rs.getString("full_name"),
                        instant(rs,"created_at"),ApplicationStatus.valueOf(rs.getString("status"))));
        var next=jdbc.query("""
                SELECT i.id,a.id AS application_id,p.id AS post_id,p.title,a.recruitment_round,
                       i.round_no,a.full_name,i.scheduled_at,i.ends_at,i.status
                """ + INTERVIEWS + " ORDER BY i.scheduled_at,i.id LIMIT :limit",
                args,(rs,n)->new EmployerDashboardDetails.UpcomingInterview(rs.getLong("id"),rs.getLong("application_id"),
                        rs.getLong("post_id"),rs.getString("title"),rs.getInt("recruitment_round"),rs.getInt("round_no"),
                        rs.getString("full_name"),instant(rs,"scheduled_at"),instant(rs,"ends_at"),
                        InterviewStatus.valueOf(rs.getString("status"))));
        var ending=jdbc.query("""
                SELECT p.id,p.title,p.recruitment_round,LEAST(p.expire_date,p.paid_until) AS expires_at
                """ + POSTS + EXPIRING + " ORDER BY expires_at,p.id LIMIT :limit",
                args,(rs,n)->new EmployerDashboardDetails.ExpiringPost(rs.getLong("id"),rs.getString("title"),
                        rs.getInt("recruitment_round"),instant(rs,"expires_at")));
        return new EmployerDashboardDetails.Tasks(now,companyId,newApplications,interviews,expiring,7,recent,next,ending);
    }

    public EmployerDashboardDetails.Applications applications(long companyId, long employerId, Long postId,
            Integer round, DashboardPeriod period, Instant now) {
        var args=scope(companyId,employerId).addValue("postId",postId).addValue("round",round)
                .addValue("from",Timestamp.from(period.fromInclusive())).addValue("to",Timestamp.from(period.toExclusive()))
                .addValue("zone",period.zoneId()).addValue("unit",period.groupBy()==DashboardPeriod.GroupBy.MONTH?"month":"day");
        String filters=(postId==null?"":" AND p.id=:postId")+(round==null?"":" AND a.recruitment_round=:round")
                +" AND a.created_at>=:from AND a.created_at<:to";
        Map<LocalDate,Long> counts=new LinkedHashMap<>();
        jdbc.query("""
                SELECT CAST(date_trunc(:unit,a.created_at AT TIME ZONE :zone) AS date) AS bucket,count(*) AS total
                """+APPLICATIONS+filters+" GROUP BY 1 ORDER BY 1",args,rs->{
                    counts.put(rs.getObject("bucket",LocalDate.class),rs.getLong("total"));
                });
        return new EmployerDashboardDetails.Applications(now,companyId,postId,round,DashboardResponse.Period.from(period),
                counts.values().stream().mapToLong(Long::longValue).sum(),period.series(counts));
    }

    public PageResponse<EmployerDashboardDetails.Performance> performance(long companyId, long employerId,
            Long postId, Integer round, int page, int size, Instant now) {
        var args=scope(companyId,employerId).addValue("postId",postId).addValue("round",round)
                .addValue("now",Timestamp.from(now)).addValue("size",size).addValue("offset",(long)page*size);
        String filter=postId==null?"":" AND p.id=:postId";
        long total=count("SELECT count(*) "+POSTS+filter,args);
        List<EmployerDashboardDetails.Performance> rows=jdbc.query("""
                SELECT p.id,p.title,p.status,p.positions AS post_positions,p.recruitment_round,
                       p.expire_date,p.paid_until,r.round_number,r.opened_at,r.closed_at,r.close_reason,
                       r.positions,r.legacy,s.applications,s.hired,
                       LEAST(p.expire_date,p.paid_until) AS expires_at,
                       EXISTS(SELECT 1
                """+POSTS+PUBLIC+"""
                       AND p.id=chosen.id) AS publicly_open
                FROM (SELECT p.id
                """+POSTS+filter+"""
                      ORDER BY p.last_modified_at DESC NULLS LAST,p.id DESC LIMIT :size OFFSET :offset) chosen
                JOIN employer_posts p ON p.id=chosen.id
                LEFT JOIN post_recruitment_rounds r ON r.post_id=p.id AND r.round_number=COALESCE(:round,p.recruitment_round)
                LEFT JOIN LATERAL (
                    SELECT count(*) AS applications,count(*) FILTER(WHERE a.status='HIRED') AS hired
                    FROM applications a WHERE a.post_id=p.id AND NOT a.is_deleted AND a.recruitment_round=r.round_number
                ) s ON TRUE ORDER BY p.last_modified_at DESC NULLS LAST,p.id DESC
                """,args,(rs,n)->performance(rs,now));
        return PageResponse.<EmployerDashboardDetails.Performance>builder().items(rows).page(page).size(size)
                .totalItems(total).totalPages((int)((total+size-1)/size)).first(page==0)
                .last(((long)page+1)*size>=total).build();
    }

    private EmployerDashboardDetails.Performance performance(ResultSet rs, Instant now) throws SQLException {
        var post=EmployerPost.builder().id(rs.getLong("id")).status(PostStatus.valueOf(rs.getString("status")))
                .positions(rs.getInt("post_positions")).recruitmentRound(rs.getInt("recruitment_round"))
                .expireDate(instant(rs,"expire_date")).paidUntil(instant(rs,"paid_until")).build();
        Integer number=(Integer)rs.getObject("round_number");
        RecruitmentRoundResponse round=null;
        if(number!=null) {
            round=RecruitmentRoundResponse.from(RecruitmentRound.builder().number(number)
                    .openedAt(instant(rs,"opened_at")).closedAt(instant(rs,"closed_at")).closeReason(rs.getString("close_reason"))
                    .positions(rs.getInt("positions")).legacy(rs.getBoolean("legacy")).build(),post,now);
        }
        long hired=rs.getLong("hired");
        int remaining=round==null?0:(int)Math.max(0,(long)round.getPositions()-hired);
        boolean accepting=round!=null && round.isCurrent() && round.getClosedAt()==null
                && remaining>0 && rs.getBoolean("publicly_open");
        return new EmployerDashboardDetails.Performance(post.getId(),rs.getString("title"),post.getStatus(),round,
                rs.getLong("applications"),hired,remaining,accepting,
                round!=null && round.isCurrent()?instant(rs,"expires_at"):null);
    }

    private long count(String sql, MapSqlParameterSource args) {
        return jdbc.queryForObject(sql,args,Long.class);
    }
    private static Instant instant(ResultSet rs,String column) throws SQLException {
        var value=rs.getTimestamp(column);
        return value==null?null:value.toInstant();
    }
}

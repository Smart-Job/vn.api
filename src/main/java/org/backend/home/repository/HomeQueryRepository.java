package org.backend.home.repository;

import lombok.RequiredArgsConstructor;
import org.backend.home.dto.response.HomeStatsResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Aggregate reads for the home screen. Native SQL because the shared Employer schema owns columns
 * (is_feature_job, urgent_hiring, ...) that are not mapped here; they are read through to_jsonb so
 * a database without them still works.
 */
@Repository
@RequiredArgsConstructor
public class HomeQueryRepository {

    // Same rules as PostPublicationPolicy.openSpecification: verified company, no standing Admin hold,
    // ACTIVE and inside its active/expire window.
    private static final String OPEN_POSTS = """
            WITH open_posts AS (
              SELECT p.* FROM employer_posts p JOIN companies c ON c.id=p.company_id
                LEFT JOIN LATERAL(SELECT new_status FROM post_moderation_reviews WHERE post_id=p.id ORDER BY id DESC LIMIT 1)e ON TRUE
               WHERE NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status='VERIFIED'
                 AND COALESCE(e.new_status NOT IN ('HIDDEN','REJECTED'),TRUE)
                 AND p.status='ACTIVE'
                 AND (p.active_date IS NULL OR p.active_date<=now())
                 AND (p.expire_date IS NULL OR p.expire_date>now()))
            """;

    private final JdbcTemplate jdbc;

    public HomeStatsResponse stats() {
        return jdbc.queryForObject(OPEN_POSTS + """
                SELECT (SELECT count(*) FROM open_posts) AS jobs,
                       (SELECT COALESCE(sum(GREATEST(COALESCE(positions,1),1)),0) FROM open_posts) AS positions,
                       (SELECT count(DISTINCT company_id) FROM open_posts) AS companies,
                       (SELECT count(DISTINCT r.user_id) FROM resumes r JOIN users u ON u.id=r.user_id
                         WHERE NOT r.is_deleted AND NOT u.is_deleted AND u.active AND u.role='JOB_SEEKER') AS candidates
                """, (rs, row) -> new HomeStatsResponse(rs.getLong("jobs"), rs.getLong("positions"),
                rs.getLong("companies"), rs.getLong("candidates")));
    }

    /** Open-post count per job position code. */
    public Map<String, Long> countOpenPostsByJobPosition() {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query(OPEN_POSTS + """
                SELECT UPPER(BTRIM(job_position_code)) AS code, count(*) AS total FROM open_posts
                 WHERE NULLIF(BTRIM(job_position_code),'') IS NOT NULL GROUP BY 1
                """, rs -> {
            counts.put(rs.getString("code"), rs.getLong("total"));
        });
        return counts;
    }

    /**
     * Most requested skill codes across open posts, most posts first. Soft skills (the "Soft skills"
     * group seeded in 0031-enrich-lookup-values) are left out: "Communication" is no use as a search chip.
     */
    public Map<String, Long> topOpenPostSkills(int limit) {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query(OPEN_POSTS + """
                SELECT UPPER(BTRIM(s.code)) AS code, count(DISTINCT o.id) AS total FROM open_posts o
                 CROSS JOIN LATERAL jsonb_array_elements_text(COALESCE(NULLIF(BTRIM(o.skill_codes),''),'[]')::jsonb) s(code)
                 WHERE BTRIM(s.code)<>''
                   AND NOT EXISTS(SELECT 1 FROM lookup_values v WHERE v.lookup_type='POST_SKILL'
                                   AND v.code=UPPER(BTRIM(s.code)) AND v.description_en='Soft skills')
                 GROUP BY 1 ORDER BY total DESC, code LIMIT ?
                """, rs -> {
            counts.put(rs.getString("code"), rs.getLong("total"));
        }, limit);
        return counts;
    }

    // Featured = is_feature_job and inside feature_start_time + feature_duration days, as in the Employer app.
    private static final String RANKED_COLUMNS = """
            o.id, o.active_date, o.skill_codes, o.job_position_code,
            COALESCE((j->>'is_feature_job')::boolean,FALSE)
              AND (j->>'feature_start_time' IS NULL OR (j->>'feature_start_time')::timestamptz<=now())
              AND (j->>'feature_start_time' IS NULL OR j->>'feature_duration' IS NULL
                   OR (j->>'feature_start_time')::timestamptz+(j->>'feature_duration')::int*interval '1 day'>now()) AS featured,
            COALESCE((j->>'urgent_hiring')::boolean,FALSE) AS urgent
            FROM open_posts o CROSS JOIN LATERAL (SELECT to_jsonb(o) AS j) r
            """;

    private static final Pattern CODE = Pattern.compile("[A-Z0-9_]+");

    private static final RowMapper<RankedPost> RANKED_POST = (rs, row) ->
            new RankedPost(rs.getLong("id"), rs.getBoolean("featured"), rs.getBoolean("urgent"));

    /** Open posts for everyone: currently featured first, then urgent, then newest. */
    public List<RankedPost> rankOpenPosts(int limit) {
        return jdbc.query(OPEN_POSTS + "SELECT id, featured, urgent FROM (SELECT " + RANKED_COLUMNS + """
                ) x ORDER BY featured DESC, urgent DESC, active_date DESC NULLS LAST, id DESC LIMIT ?
                """, RANKED_POST, limit);
    }

    /**
     * Open posts that share something with a CV: a required skill it lists, the job position it names,
     * or another position in the same category. Most overlap first (each shared skill 2, same position 3,
     * same category 1), then featured/urgent/newest.
     */
    public List<RankedPost> rankOpenPostsForCandidate(Collection<String> skillCodes, Collection<String> jobPositionCodes,
                                                      Collection<String> categoryJobPositionCodes, int limit) {
        return jdbc.query(OPEN_POSTS + "SELECT id, featured, urgent FROM (SELECT " + RANKED_COLUMNS + """
                ) x CROSS JOIN LATERAL (SELECT
                     (SELECT count(DISTINCT UPPER(BTRIM(s.code)))
                        FROM jsonb_array_elements_text(COALESCE(NULLIF(BTRIM(x.skill_codes),''),'[]')::jsonb) s(code)
                       WHERE UPPER(BTRIM(s.code))=ANY(string_to_array(?,','))) AS skill_hits,
                     COALESCE(UPPER(BTRIM(x.job_position_code))=ANY(string_to_array(?,',')),FALSE) AS position_hit,
                     COALESCE(UPPER(BTRIM(x.job_position_code))=ANY(string_to_array(?,',')),FALSE) AS category_hit) m
                 WHERE m.skill_hits>0 OR m.position_hit OR m.category_hit
                 ORDER BY m.skill_hits*2 + CASE WHEN m.position_hit THEN 3 WHEN m.category_hit THEN 1 ELSE 0 END DESC,
                          featured DESC, urgent DESC, active_date DESC NULLS LAST, id DESC
                 LIMIT ?
                """, RANKED_POST, codeList(skillCodes), codeList(jobPositionCodes), codeList(categoryJobPositionCodes),
                limit);
    }

    // Lookup codes are [A-Z0-9_]; anything else is dropped so the comma-joined list stays unambiguous.
    private static String codeList(Collection<String> codes) {
        return codes.stream().filter(code -> code != null && CODE.matcher(code).matches())
                .collect(Collectors.joining(","));
    }

    public record RankedPost(Long id, boolean featured, boolean urgentHiring) {
    }
}

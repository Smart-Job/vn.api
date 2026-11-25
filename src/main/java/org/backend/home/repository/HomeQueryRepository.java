package org.backend.home.repository;

import org.backend.home.dto.response.HomeStatsResponse;
import org.backend.post.entity.EmployerPost;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Aggregate reads for the home screen.
 */
public interface HomeQueryRepository extends Repository<EmployerPost, Long> {

    interface CodeCount {
        String getCode();
        Long getTotal();
    }

    // Keep the open-post conditions aligned with PostPublicationPolicy.openSpecification.
    @Query(value = """
            SELECT count(*) AS "openJobCount",
                   COALESCE(sum(GREATEST(COALESCE(p.positions, 1), 1)), 0) AS "openPositionCount",
                   count(DISTINCT p.company_id) AS "hiringCompanyCount",
                   (SELECT count(DISTINCT r.user_id) FROM resumes r JOIN users u ON u.id = r.user_id
                    WHERE NOT r.is_deleted AND NOT u.is_deleted AND u.active AND u.role = 'JOB_SEEKER') AS "candidateProfileCount"
            FROM employer_posts p
            JOIN companies c ON c.id = p.company_id
            WHERE NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status = 'VERIFIED'
              AND COALESCE((SELECT r.new_status FROM post_moderation_reviews r
                            WHERE r.post_id = p.id ORDER BY r.id DESC LIMIT 1), '')
                  NOT IN ('HIDDEN', 'REJECTED')
              AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= now())
              AND (p.expire_date IS NULL OR p.expire_date > now())
            """, nativeQuery = true)
    HomeStatsResponse stats();

    @Query(value = """
            SELECT UPPER(BTRIM(p.job_position_code)) AS "code", count(*) AS "total"
            FROM employer_posts p
            JOIN companies c ON c.id = p.company_id
            WHERE NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status = 'VERIFIED'
              AND COALESCE((SELECT r.new_status FROM post_moderation_reviews r
                            WHERE r.post_id = p.id ORDER BY r.id DESC LIMIT 1), '')
                  NOT IN ('HIDDEN', 'REJECTED')
              AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= now())
              AND (p.expire_date IS NULL OR p.expire_date > now())
              AND NULLIF(BTRIM(p.job_position_code), '') IS NOT NULL
            GROUP BY 1
            """, nativeQuery = true)
    List<CodeCount> findOpenPostCountsByJobPosition();

    default Map<String, Long> countOpenPostsByJobPosition() {
        return toCountMap(findOpenPostCountsByJobPosition());
    }

    /** Soft skills are excluded from popular search chips. */
    @Query(value = """
            SELECT UPPER(TRIM(s.code)) AS "code", count(DISTINCT p.id) AS "total"
            FROM employer_posts p
            JOIN companies c ON c.id = p.company_id
            CROSS JOIN jsonb_array_elements_text(CAST(
              CASE WHEN p.skill_codes IS NULL OR TRIM(p.skill_codes) = ''
                   THEN '[]' ELSE p.skill_codes END AS jsonb
            )) s(code)
            WHERE NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status = 'VERIFIED'
              AND COALESCE((SELECT r.new_status FROM post_moderation_reviews r
                            WHERE r.post_id = p.id ORDER BY r.id DESC LIMIT 1), '')
                  NOT IN ('HIDDEN', 'REJECTED')
              AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= now())
              AND (p.expire_date IS NULL OR p.expire_date > now())
              AND TRIM(s.code) <> ''
              AND NOT EXISTS (
                SELECT 1 FROM lookup_values v
                WHERE v.lookup_type = 'POST_SKILL'
                  AND v.code = UPPER(TRIM(s.code))
                  AND v.description_en = 'Soft skills'
              )
            GROUP BY UPPER(TRIM(s.code))
            ORDER BY "total" DESC, "code"
            LIMIT :limit
            """, nativeQuery = true)
    List<CodeCount> findTopOpenPostSkills(@Param("limit") int limit);

    default Map<String, Long> topOpenPostSkills(int limit) {
        return toCountMap(findTopOpenPostSkills(limit));
    }

    /** Open posts for everyone: featured first, then newest. */
    @Query(value = """
            SELECT p.id AS "id",
                   COALESCE(p.featured_until > now(), FALSE) AS "featured"
            FROM employer_posts p
            JOIN companies c ON c.id = p.company_id
            WHERE NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status = 'VERIFIED'
              AND COALESCE((SELECT r.new_status FROM post_moderation_reviews r
                            WHERE r.post_id = p.id ORDER BY r.id DESC LIMIT 1), '')
                  NOT IN ('HIDDEN', 'REJECTED')
              AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= now())
              AND (p.expire_date IS NULL OR p.expire_date > now())
            ORDER BY "featured" DESC, p.active_date DESC NULLS LAST, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<RankedPost> rankOpenPosts(@Param("limit") int limit);

    /** Shared skills score 2, the same position scores 3, and another position in its category scores 1. */
    @Query(value = """
            SELECT p.id AS "id",
                   COALESCE(p.featured_until > now(), FALSE) AS "featured"
            FROM employer_posts p
            JOIN companies c ON c.id = p.company_id
            CROSS JOIN LATERAL (
              SELECT (SELECT count(DISTINCT UPPER(BTRIM(s.code)))
                      FROM jsonb_array_elements_text(
                        CAST(COALESCE(NULLIF(BTRIM(p.skill_codes), ''), '[]') AS jsonb)
                      ) s(code)
                      WHERE UPPER(BTRIM(s.code)) = ANY(string_to_array(:skillCodes, ','))) AS skill_hits,
                     COALESCE(UPPER(BTRIM(p.job_position_code)) = ANY(string_to_array(:jobPositionCodes, ',')), FALSE)
                       AS position_hit,
                     COALESCE(UPPER(BTRIM(p.job_position_code)) = ANY(string_to_array(:categoryJobPositionCodes, ',')), FALSE)
                       AS category_hit
            ) similarity
            WHERE NOT p.is_deleted AND NOT c.is_deleted AND c.verification_status = 'VERIFIED'
              AND COALESCE((SELECT r.new_status FROM post_moderation_reviews r
                            WHERE r.post_id = p.id ORDER BY r.id DESC LIMIT 1), '')
                  NOT IN ('HIDDEN', 'REJECTED')
              AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= now())
              AND (p.expire_date IS NULL OR p.expire_date > now())
              AND (similarity.skill_hits > 0 OR similarity.position_hit OR similarity.category_hit)
            ORDER BY similarity.skill_hits * 2
                     + CASE WHEN similarity.position_hit THEN 3 WHEN similarity.category_hit THEN 1 ELSE 0 END DESC,
                     "featured" DESC, p.active_date DESC NULLS LAST, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<RankedPost> findRankedOpenPostsForCandidate(
            @Param("skillCodes") String skillCodes,
            @Param("jobPositionCodes") String jobPositionCodes,
            @Param("categoryJobPositionCodes") String categoryJobPositionCodes,
            @Param("limit") int limit);

    default List<RankedPost> rankOpenPostsForCandidate(Collection<String> skillCodes,
                                                       Collection<String> jobPositionCodes,
                                                       Collection<String> categoryJobPositionCodes, int limit) {
        return findRankedOpenPostsForCandidate(
                codeList(skillCodes), codeList(jobPositionCodes), codeList(categoryJobPositionCodes), limit);
    }

    private static Map<String, Long> toCountMap(List<CodeCount> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        rows.forEach(row -> counts.put(row.getCode(), row.getTotal()));
        return counts;
    }

    // Lookup codes are [A-Z0-9_]; anything else is dropped so comma-separated values stay unambiguous.
    private static String codeList(Collection<String> codes) {
        Pattern code = Pattern.compile("[A-Z0-9_]+");
        return codes.stream().filter(value -> value != null && code.matcher(value).matches())
                .collect(Collectors.joining(","));
    }

    record RankedPost(Long id, boolean featured) {
    }
}

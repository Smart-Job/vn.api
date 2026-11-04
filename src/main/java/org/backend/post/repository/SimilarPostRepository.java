package org.backend.post.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Ranks open jobs using the same publication rules as the public job search. */
@Repository
@RequiredArgsConstructor
public class SimilarPostRepository {
    private final JdbcTemplate jdbc;

    public List<Long> findSimilarPostIds(Long sourceId, int limit) {
        return jdbc.queryForList("""
                WITH open_posts AS (
                  SELECT p.* FROM employer_posts p JOIN companies c ON c.id = p.company_id
                    LEFT JOIN LATERAL (
                      SELECT new_status FROM post_moderation_reviews
                      WHERE post_id = p.id ORDER BY id DESC LIMIT 1
                    ) moderation ON TRUE
                   WHERE NOT p.is_deleted AND NOT c.is_deleted
                     AND c.verification_status = 'VERIFIED'
                     AND COALESCE(moderation.new_status NOT IN ('HIDDEN', 'REJECTED'), TRUE)
                     AND p.status = 'ACTIVE'
                     AND (p.active_date IS NULL OR p.active_date <= now())
                     AND (p.expire_date IS NULL OR p.expire_date > now())
                )
                SELECT candidate.id FROM open_posts candidate
                  JOIN employer_posts source ON source.id = ?
                  LEFT JOIN addresses candidate_address ON candidate_address.id = candidate.location_id
                  LEFT JOIN addresses source_address ON source_address.id = source.location_id
                  CROSS JOIN LATERAL (
                    SELECT
                      CASE WHEN NULLIF(UPPER(BTRIM(candidate.job_position_code)), '') =
                                NULLIF(UPPER(BTRIM(source.job_position_code)), '') THEN 8 ELSE 0 END
                      + LEAST(3, (SELECT COUNT(DISTINCT UPPER(BTRIM(skill.code)))
                          FROM jsonb_array_elements_text(COALESCE(NULLIF(BTRIM(candidate.skill_codes), ''), '[]')::jsonb) skill(code)
                          WHERE EXISTS (SELECT 1 FROM jsonb_array_elements_text(
                              COALESCE(NULLIF(BTRIM(source.skill_codes), ''), '[]')::jsonb) source_skill(code)
                              WHERE UPPER(BTRIM(source_skill.code)) = UPPER(BTRIM(skill.code))))) * 3
                      + CASE WHEN NULLIF(UPPER(BTRIM(candidate.experience_level_code)), '') =
                                  NULLIF(UPPER(BTRIM(source.experience_level_code)), '') THEN 2 ELSE 0 END
                      + CASE WHEN candidate_address.province_code = source_address.province_code THEN 2 ELSE 0 END
                      + CASE WHEN NULLIF(UPPER(BTRIM(candidate.work_type)), '') =
                                  NULLIF(UPPER(BTRIM(source.work_type)), '') THEN 1 ELSE 0 END
                      + CASE WHEN NULLIF(UPPER(BTRIM(candidate.job_type)), '') =
                                  NULLIF(UPPER(BTRIM(source.job_type)), '') THEN 1 ELSE 0 END AS score
                  ) similarity
                 WHERE candidate.id <> source.id
                 ORDER BY similarity.score DESC, candidate.listing_priority DESC NULLS LAST,
                          candidate.active_date DESC NULLS LAST, candidate.id DESC
                 LIMIT ?
                """, Long.class, sourceId, limit);
    }
}

package org.backend.post.repository;

import org.backend.post.entity.EmployerPost;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;

/** Ranks open jobs using the same publication rules as the public job search. */
public interface SimilarPostRepository extends Repository<EmployerPost, Long> {
    @Query(value = """
                SELECT candidate.id FROM employer_posts candidate
                  JOIN companies company ON company.id = candidate.company_id
                  JOIN employer_posts source ON source.id = :sourceId
                  LEFT JOIN addresses candidate_address ON candidate_address.id = candidate.location_id
                  LEFT JOIN addresses source_address ON source_address.id = source.location_id
                  CROSS JOIN LATERAL (
                    SELECT
                      CASE WHEN NULLIF(UPPER(BTRIM(candidate.job_position_code)), '') =
                                NULLIF(UPPER(BTRIM(source.job_position_code)), '') THEN 8 ELSE 0 END
                      + LEAST(3, (SELECT COUNT(DISTINCT UPPER(BTRIM(skill.code)))
                          FROM jsonb_array_elements_text(CAST(COALESCE(NULLIF(BTRIM(candidate.skill_codes), ''), '[]') AS jsonb)) skill(code)
                          WHERE EXISTS (SELECT 1 FROM jsonb_array_elements_text(
                              CAST(COALESCE(NULLIF(BTRIM(source.skill_codes), ''), '[]') AS jsonb)) source_skill(code)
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
                   AND NOT candidate.is_deleted AND NOT company.is_deleted
                   AND company.verification_status = 'VERIFIED'
                   AND COALESCE((SELECT r.new_status FROM post_moderation_reviews r
                                 WHERE r.post_id = candidate.id ORDER BY r.id DESC LIMIT 1), '')
                       NOT IN ('HIDDEN', 'REJECTED')
                   AND candidate.status = 'ACTIVE'
                   AND (candidate.active_date IS NULL OR candidate.active_date <= now())
                   AND (candidate.expire_date IS NULL OR candidate.expire_date > now())
                 ORDER BY similarity.score DESC, candidate.listing_priority DESC NULLS LAST,
                          candidate.active_date DESC NULLS LAST, candidate.id DESC
                 LIMIT :limit
                """, nativeQuery = true)
    List<Long> findSimilarPostIds(@Param("sourceId") Long sourceId, @Param("limit") int limit);
}

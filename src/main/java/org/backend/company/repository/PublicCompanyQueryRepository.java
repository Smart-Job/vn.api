package org.backend.company.repository;

import org.backend.company.entity.Company;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/** Ranking and open-post counts for public company cards. */
public interface PublicCompanyQueryRepository extends Repository<Company, Long> {
    interface OpenPostCount {
        Long getCompanyId();
        Long getOpenPostCount();
    }

    interface FeaturedRank extends OpenPostCount {
        Integer getListingPriority();
    }

    @Query(value = """
            SELECT c.id AS "companyId", count(*) AS "openPostCount",
                   COALESCE(subscription.listing_priority, free_plan.listing_priority, 0) AS "listingPriority"
            FROM employer_posts p
            JOIN companies c ON c.id = p.company_id
                AND NOT c.is_deleted AND c.verification_status = 'VERIFIED'
            LEFT JOIN LATERAL (
              SELECT new_status FROM post_moderation_reviews
              WHERE post_id = p.id ORDER BY id DESC LIMIT 1
            ) review ON TRUE
            LEFT JOIN company_subscriptions subscription ON subscription.company_id = c.id
                AND subscription.status = 'ACTIVE'
                AND subscription.starts_at <= :now AND subscription.ends_at > :now
            LEFT JOIN subscription_plans free_plan ON free_plan.is_free AND NOT free_plan.is_deleted
            WHERE NOT p.is_deleted AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= :now)
              AND (p.expire_date IS NULL OR p.expire_date > :now)
              AND COALESCE(review.new_status NOT IN ('HIDDEN', 'REJECTED'), TRUE)
            GROUP BY c.id, c.name, subscription.listing_priority, free_plan.listing_priority
            ORDER BY "listingPriority" DESC, "openPostCount" DESC, lower(c.name) ASC NULLS LAST, c.id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<FeaturedRank> findFeaturedRanks(@Param("limit") int limit, @Param("now") Instant now);

    @Query(value = """
            SELECT p.company_id AS "companyId", count(*) AS "openPostCount"
            FROM employer_posts p
            LEFT JOIN LATERAL (
              SELECT new_status FROM post_moderation_reviews
              WHERE post_id = p.id ORDER BY id DESC LIMIT 1
            ) review ON TRUE
            WHERE p.company_id IN (:ids) AND NOT p.is_deleted AND p.status = 'ACTIVE'
              AND (p.active_date IS NULL OR p.active_date <= :now)
              AND (p.expire_date IS NULL OR p.expire_date > :now)
              AND COALESCE(review.new_status NOT IN ('HIDDEN', 'REJECTED'), TRUE)
            GROUP BY p.company_id
            """, nativeQuery = true)
    List<OpenPostCount> countOpenPosts(@Param("ids") Collection<Long> ids, @Param("now") Instant now);
}

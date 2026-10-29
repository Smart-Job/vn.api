package org.backend.payment.repository;

import org.backend.payment.entity.PostDailyStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

public interface PostDailyStatRepository extends JpaRepository<PostDailyStat, PostDailyStat.Key> {

    List<PostDailyStat> findByPostIdOrderByStatDateAsc(Long postId);

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO post_daily_stats(post_id, stat_date, featured_impressions) VALUES (:postId, :date, 1)
            ON CONFLICT (post_id, stat_date) DO UPDATE SET featured_impressions = post_daily_stats.featured_impressions + 1
            """, nativeQuery = true)
    int incrementFeaturedImpressions(@Param("postId") Long postId, @Param("date") LocalDate date);

    @Transactional
    @Modifying
    @Query(value = """
            INSERT INTO post_daily_stats(post_id, stat_date, detail_views) VALUES (:postId, :date, 1)
            ON CONFLICT (post_id, stat_date) DO UPDATE SET detail_views = post_daily_stats.detail_views + 1
            """, nativeQuery = true)
    int incrementDetailViews(@Param("postId") Long postId, @Param("date") LocalDate date);
}

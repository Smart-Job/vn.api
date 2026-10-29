package org.backend.payment.repository;

import org.backend.payment.entity.PostFeaturedPeriod;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PostFeaturedPeriodRepository extends JpaRepository<PostFeaturedPeriod, Long> {

    List<PostFeaturedPeriod> findByPostIdOrderByStartsAtAsc(Long postId);

    /** Kỳ nổi bật không có lượt dùng tương ứng — đối soát. */
    @Query("""
            select f.id from PostFeaturedPeriod f
            where not exists (select 1 from SubscriptionUsage u
                  where u.feature = org.backend.payment.enums.SubscriptionFeature.FEATURED
                    and u.refType = org.backend.payment.enums.UsageRefType.FEATURED_PERIOD and u.refId = f.id)
            """)
    List<Long> findIdsWithoutUsage();
}

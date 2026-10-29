package org.backend.payment.repository;

import org.backend.payment.entity.PostPublication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PostPublicationRepository extends JpaRepository<PostPublication, Long> {

    List<PostPublication> findByPostIdOrderByStartsAtDesc(Long postId);

    /** Lần đăng không có lượt dùng tương ứng — đối soát. */
    @Query("""
            select p.id from PostPublication p
            where not exists (select 1 from SubscriptionUsage u
                  where u.feature = org.backend.payment.enums.SubscriptionFeature.POST_PUBLISH
                    and u.refType = org.backend.payment.enums.UsageRefType.POST_PUBLICATION and u.refId = p.id)
            """)
    List<Long> findIdsWithoutUsage();
}

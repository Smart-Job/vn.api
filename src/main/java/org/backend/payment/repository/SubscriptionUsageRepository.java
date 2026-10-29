package org.backend.payment.repository;

import org.backend.payment.entity.SubscriptionUsage;
import org.backend.payment.enums.SubscriptionFeature;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SubscriptionUsageRepository extends JpaRepository<SubscriptionUsage, Long> {

    interface FeatureUsage {
        SubscriptionFeature getFeature(); Long getUses(); Long getQuantity();
    }

    /** Đã dùng trong chu kỳ {@code [from, to)} của một đăng ký trả phí. */
    @Query("""
            select coalesce(sum(u.quantity), 0) from SubscriptionUsage u
            where u.subscriptionId = :subscriptionId and u.feature = :feature and u.usedAt >= :from and u.usedAt < :to
            """)
    long sumUsedBySubscription(@Param("subscriptionId") Long subscriptionId, @Param("feature") SubscriptionFeature feature,
                               @Param("from") Instant from, @Param("to") Instant to);

    /** Đã dùng trong tháng dương lịch khi công ty ở gói Miễn phí (lượt của gói trả phí cũ không tính). */
    @Query("""
            select coalesce(sum(u.quantity), 0) from SubscriptionUsage u
            where u.companyId = :companyId and u.subscriptionId is null and u.feature = :feature
              and u.usedAt >= :from and u.usedAt < :to
            """)
    long sumUsedFree(@Param("companyId") Long companyId, @Param("feature") SubscriptionFeature feature,
                     @Param("from") Instant from, @Param("to") Instant to);

    /** Lượt dùng theo tính năng trong khoảng thời gian — thống kê admin. */
    @Query("""
            select u.feature as feature, count(u) as uses, sum(u.quantity) as quantity from SubscriptionUsage u
            where u.usedAt >= :from and u.usedAt < :to group by u.feature order by u.feature
            """)
    List<FeatureUsage> sumByFeature(@Param("from") Instant from, @Param("to") Instant to);

    List<SubscriptionUsage> findTop50ByCompanyIdOrderByUsedAtDescIdDesc(Long companyId);
}

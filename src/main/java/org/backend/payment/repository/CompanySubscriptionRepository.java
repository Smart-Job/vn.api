package org.backend.payment.repository;

import jakarta.persistence.LockModeType;
import org.backend.payment.entity.CompanySubscription;
import org.backend.payment.enums.SubscriptionStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CompanySubscriptionRepository extends JpaRepository<CompanySubscription, Long>,
        JpaSpecificationExecutor<CompanySubscription> {

    interface CurrentPlan {
        Long getCompanyId();
        String getPlanCode();
        String getPlanName();
        String getBadgeLabel();
        Integer getListingPriority();
    }

    interface PlanCompanies {
        String getPlanCode(); Long getCompanies();
    }

    Optional<CompanySubscription> findFirstByCompanyIdAndStatus(Long companyId, SubscriptionStatus status);

    @Query("""
            select s.companyId as companyId, s.planCode as planCode, s.planName as planName,
                   s.badgeLabel as badgeLabel, s.listingPriority as listingPriority
            from CompanySubscription s
            where s.companyId in :ids and s.status = org.backend.payment.enums.SubscriptionStatus.ACTIVE
              and s.startsAt <= :now and s.endsAt > :now
            """)
    List<CurrentPlan> findCurrentByCompanyIds(@Param("ids") Collection<Long> ids, @Param("now") Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from CompanySubscription s where s.companyId = :companyId and s.status = org.backend.payment.enums.SubscriptionStatus.ACTIVE")
    Optional<CompanySubscription> findActiveForUpdate(@Param("companyId") Long companyId);

    List<CompanySubscription> findAllByCompanyIdOrderByStartsAtDescIdDesc(Long companyId);

    @Query("""
            select s.id from CompanySubscription s
            where s.status = org.backend.payment.enums.SubscriptionStatus.ACTIVE and s.endsAt <= :now
            order by s.endsAt asc
            """)
    List<Long> findDueToExpire(@Param("now") Instant now, Pageable limit);

    @Query("""
            select s.id from CompanySubscription s
            where s.status = org.backend.payment.enums.SubscriptionStatus.ACTIVE and s.expiringNotifiedAt is null
              and s.endsAt > :now and s.endsAt <= :until
            order by s.endsAt asc
            """)
    List<Long> findExpiringSoon(@Param("now") Instant now, @Param("until") Instant until, Pageable limit);

    /** Giành quyền gửi email "gói sắp hết hạn"; trả 0 nếu đã gửi hoặc gói không còn ACTIVE. */
    @Transactional
    @Modifying
    @Query("""
            update CompanySubscription s set s.expiringNotifiedAt = :now
            where s.id = :id and s.expiringNotifiedAt is null and s.status = org.backend.payment.enums.SubscriptionStatus.ACTIVE
            """)
    int claimExpiringNotice(@Param("id") Long id, @Param("now") Instant now);

    long countByStatusAndPlanCode(SubscriptionStatus status, String planCode);

    long countByStatusAndEndsAtAfter(SubscriptionStatus status, Instant after);

    long countByStatusAndEndsAtBetween(SubscriptionStatus status, Instant from, Instant to);

    @Query("""
            select s.planCode as planCode, count(distinct s.companyId) as companies from CompanySubscription s
            where s.status = org.backend.payment.enums.SubscriptionStatus.ACTIVE and s.startsAt <= :now and s.endsAt > :now
            group by s.planCode order by s.planCode
            """)
    List<PlanCompanies> countActiveByPlan(@Param("now") Instant now);
}

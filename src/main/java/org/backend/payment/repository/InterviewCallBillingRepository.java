package org.backend.payment.repository;

import jakarta.persistence.LockModeType;
import org.backend.payment.entity.InterviewCallBilling;
import org.backend.payment.enums.CallBillingStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InterviewCallBillingRepository extends JpaRepository<InterviewCallBilling, Long>,
        JpaSpecificationExecutor<InterviewCallBilling> {

    Optional<InterviewCallBilling> findByInterviewId(Long interviewId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from InterviewCallBilling b where b.interviewId = :interviewId")
    Optional<InterviewCallBilling> findByInterviewIdForUpdate(@Param("interviewId") Long interviewId);

    /** Phút đang giữ cho các buổi chưa quyết toán của công ty. */
    @Query("""
            select coalesce(sum(b.reservedMinutes), 0) from InterviewCallBilling b
            where b.companyId = :companyId and b.status in (org.backend.payment.enums.CallBillingStatus.RESERVED,
                  org.backend.payment.enums.CallBillingStatus.PENDING_SETTLEMENT)
            """)
    long sumReserved(@Param("companyId") Long companyId);

    @Query("""
            select coalesce(sum(b.reservedMinutes), 0) from InterviewCallBilling b
            where b.status in (org.backend.payment.enums.CallBillingStatus.RESERVED,
                  org.backend.payment.enums.CallBillingStatus.PENDING_SETTLEMENT)
            """)
    long sumAllReserved();

    long countByShortfallMinutesGreaterThan(int minutes);

    /** Buổi có số phút đã trừ khác tổng lượt dùng phút đã ghi — đối soát. */
    @Query("""
            select b.id from InterviewCallBilling b
            where b.chargedMinutes <> coalesce((select sum(u.quantity) from SubscriptionUsage u
                  where u.feature = org.backend.payment.enums.SubscriptionFeature.INTERVIEW_MINUTES
                    and u.refType = org.backend.payment.enums.UsageRefType.INTERVIEW_CALL_BILLING
                    and u.refId = b.id), 0)
            """)
    List<Long> findIdsWithMinuteUsageMismatch();

    @Query("select b.interviewId from InterviewCallBilling b where b.status in :statuses order by b.lastModifiedAt asc")
    List<Long> findInterviewIdsByStatusIn(@Param("statuses") Collection<CallBillingStatus> statuses, Pageable limit);
}

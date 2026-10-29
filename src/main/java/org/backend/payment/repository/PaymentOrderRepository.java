package org.backend.payment.repository;

import jakarta.persistence.LockModeType;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.enums.PurchaseType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PaymentOrderRepository extends JpaRepository<PaymentOrder, Long>, JpaSpecificationExecutor<PaymentOrder> {

    interface DailyRevenue {
        String getDay(); Long getOrders(); Long getRevenue();
    }

    interface PlanRevenue {
        String getPlanCode(); PurchaseType getPurchaseType(); Long getOrders(); Long getRevenue(); Long getDiscount(); Long getCredit();
    }

    interface StatusCount {
        PaymentOrderStatus getStatus(); Long getOrders();
    }

    Optional<PaymentOrder> findByCode(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PaymentOrder o where o.code = :code")
    Optional<PaymentOrder> findByCodeForUpdate(@Param("code") String code);

    boolean existsByCode(String code);

    boolean existsByGatewayTxnNoAndStatusAndIdNot(String gatewayTxnNo, PaymentOrderStatus status, Long id);

    long countByCompanyIdAndStatusAndCancelRequestedAtIsNull(Long companyId, PaymentOrderStatus status);

    long countByCompanyIdAndCreatedAtAfter(Long companyId, Instant after);

    @Query("""
            select o.code from PaymentOrder o
            where o.status = org.backend.payment.enums.PaymentOrderStatus.PENDING
              and o.createdAt < :createdBefore
              and (o.lastQueriedAt is null or o.lastQueriedAt < :queriedBefore)
            order by o.createdAt asc
            """)
    List<String> findReconcileCandidates(@Param("createdBefore") Instant createdBefore,
                                         @Param("queriedBefore") Instant queriedBefore, Pageable limit);

    /** Doanh thu theo ngày giờ Việt Nam (ngày dạng {@code yyyy-MM-dd}). */
    @Query(value = """
            SELECT TO_CHAR(paid_at AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYY-MM-DD') AS day, COUNT(*) AS orders,
                   SUM(amount_vnd) AS revenue
            FROM payment_orders WHERE status = 'SUCCESS' AND paid_at >= :from AND paid_at < :to
            GROUP BY 1 ORDER BY 1
            """, nativeQuery = true)
    List<DailyRevenue> sumRevenueByDay(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select o.planCode as planCode, o.purchaseType as purchaseType, count(o) as orders, sum(o.amountVnd) as revenue,
                   sum(o.discountAmount) as discount, sum(o.creditAmount) as credit
            from PaymentOrder o
            where o.status = org.backend.payment.enums.PaymentOrderStatus.SUCCESS and o.paidAt >= :from and o.paidAt < :to
            group by o.planCode, o.purchaseType
            order by o.planCode, o.purchaseType
            """)
    List<PlanRevenue> sumRevenueByPlan(@Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select o.status as status, count(o) as orders from PaymentOrder o
            where o.createdAt >= :from and o.createdAt < :to group by o.status
            """)
    List<StatusCount> countByStatus(@Param("from") Instant from, @Param("to") Instant to);

    /** Đơn mua gói đã SUCCESS nhưng chưa gắn đăng ký (cần admin xử lý). */
    @Query("""
            select o.code from PaymentOrder o
            where o.status = org.backend.payment.enums.PaymentOrderStatus.SUCCESS
              and o.planId is not null and o.subscriptionId is null
            """)
    List<String> findSuccessCodesWithoutSubscription();
}

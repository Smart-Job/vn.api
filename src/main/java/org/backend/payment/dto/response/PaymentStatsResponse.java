package org.backend.payment.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.enums.PurchaseType;
import org.backend.payment.enums.SubscriptionFeature;

import java.time.Instant;
import java.util.List;

/** Thống kê admin: doanh thu (tiền VNPay sandbox thực nhận), công ty theo gói, lượt dùng hạn mức. */
@Getter
@Builder
public class PaymentStatsResponse {
    private String label;
    private Instant from;
    private Instant to;
    private List<DailyRevenue> revenueByDay;
    private List<PlanRevenue> revenueByPlan;
    private List<StatusCount> ordersByStatus;
    private List<PlanCompanies> companiesByPlan;
    private List<FeatureUsage> usageByFeature;
    private Current current;
    private long revenueVnd;
    private long ordersNeedingAttentionNow;
    private List<PlanPerformance> planPerformance;
    private List<org.backend.dashboard.DashboardResponse.TrendPoint> revenueSeries;

    public record PlanPerformance(String planCode, String planName, long successfulOrders,
                                  long revenueVnd, long activeCompaniesNow) {}

    /** @param day {@code yyyy-MM-dd} theo giờ Việt Nam */
    public record DailyRevenue(String day, long orders, long revenue) {
    }

    public record PlanRevenue(String planCode, PurchaseType purchaseType, long orders, long revenue, long discount,
                              long credit) {
    }

    public record StatusCount(PaymentOrderStatus status, long orders) {
    }

    public record PlanCompanies(String planCode, long companies) {
    }

    public record FeatureUsage(SubscriptionFeature feature, long uses, long quantity) {
    }

    /** Số liệu tại thời điểm gọi (không theo khoảng from–to). */
    public record Current(long paidCompanies, long expiringIn7Days, long reservedMinutes, long featuredPosts,
                          long overQuotaInterviews) {
    }
}

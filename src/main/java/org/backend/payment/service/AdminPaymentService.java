package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.payment.dto.request.CallBillingFilterRequest;
import org.backend.payment.dto.request.PaymentOrderFilterRequest;
import org.backend.payment.dto.request.AdminPaymentOrderFilterRequest;
import org.backend.dashboard.DashboardPeriod;
import org.backend.payment.repository.SubscriptionPlanRepository;
import org.backend.payment.dto.response.CallBillingResponse;
import org.backend.payment.dto.response.GatewayLogResponse;
import org.backend.payment.dto.response.PaymentOrderResponse;
import org.backend.payment.dto.response.PaymentReconciliationResponse;
import org.backend.payment.dto.response.PaymentStatsResponse;
import org.backend.payment.entity.InterviewCallBilling;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.SubscriptionStatus;
import org.backend.payment.permissions.PaymentPermission;
import org.backend.payment.repository.CompanySubscriptionRepository;
import org.backend.payment.repository.InterviewCallBillingRepository;
import org.backend.payment.repository.PaymentGatewayLogRepository;
import org.backend.payment.repository.PaymentOrderRepository;
import org.backend.payment.repository.PostFeaturedPeriodRepository;
import org.backend.payment.repository.PostPublicationRepository;
import org.backend.payment.repository.SubscriptionUsageRepository;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Admin: đơn mua gói + log cổng, kiểm tra lại, phút gọi theo buổi, thống kê doanh thu / hạn mức, đối soát. */
@Service
@RequiredArgsConstructor
public class AdminPaymentService {
    private static final int RECONCILE_LIMIT = 100;

    private final PaymentOrderRepository orderRepository;
    private final SubscriptionPlanRepository planRepository;
    private final PaymentGatewayLogRepository logRepository;
    private final InterviewCallBillingRepository billingRepository;
    private final CompanySubscriptionRepository subscriptionRepository;
    private final SubscriptionUsageRepository usageRepository;
    private final PostPublicationRepository publicationRepository;
    private final PostFeaturedPeriodRepository featuredRepository;
    private final EmployerPostRepository postRepository;
    private final CompanyRepository companyRepository;
    private final PaymentReconcileService reconcileService;
    private final CallMinuteBillingService billingService;
    private final AdminAccessPolicy access;
    private final AdminAuditService auditService;
    private final PlatformTransactionManager transactionManager;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<PaymentOrderResponse> searchOrders(PaymentOrderFilterRequest request) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        PaymentOrderFilterRequest filter = request == null ? new PaymentOrderFilterRequest() : request;
        Page<PaymentOrder> page = orderRepository.findAll(filter.toSpecification(), filter.toPageable());
        Map<Long, String> names = companyNames(page.map(PaymentOrder::getCompanyId).getContent());
        return PageResponse.from(page.map(order -> PaymentOrderResponse.forAdmin(order)
                .companyName(names.get(order.getCompanyId())).build()));
    }

    @Transactional(readOnly = true)
    public PaymentOrderResponse getOrder(String code) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        PaymentOrder order = orderRepository.findByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND));
        return PaymentOrderResponse.forAdmin(order)
                .companyName(companyNames(List.of(order.getCompanyId())).get(order.getCompanyId()))
                .gatewayLogs(logRepository.findByOrderCodeOrderByCreatedAtAscIdAsc(code).stream().map(GatewayLogResponse::from).toList())
                .build();
    }

    /** "Kiểm tra lại với VNPay": QueryDR ngay, gọi cổng ngoài transaction. */
    public PaymentOrderResponse requery(String code) {
        User actor = inTransaction(() -> {
            User admin = access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_WALLET_ADJUST);
            orderRepository.findByCode(code).orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PAYMENT_ORDER_NOT_FOUND));
            return admin;
        });
        GatewayResultType result = reconcileService.reconcile(code);
        inTransaction(() -> {
            auditService.record(actor, "PAYMENT_ORDER_REQUERY", "PAYMENT_ORDER",
                    orderRepository.findByCode(code).map(PaymentOrder::getId).orElse(null), Map.of(),
                    Map.of("result", result == null ? "NOT_PENDING" : result.name()));
            return null;
        });
        return inTransaction(() -> getOrder(code));
    }

    @Transactional(readOnly = true)
    public PageResponse<CallBillingResponse> searchBillings(CallBillingFilterRequest request) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        CallBillingFilterRequest filter = request == null ? new CallBillingFilterRequest() : request;
        return PageResponse.from(billingRepository.findAll(filter.toSpecification(), filter.toPageable())
                .map(CallBillingResponse::from));
    }

    /** Quyết toán tay khi đồng bộ VideoSDK lỗi quá lâu: dùng số liệu thời lượng hiện có. */
    public CallBillingResponse settle(Long interviewId) {
        User actor = inTransaction(() -> access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_WALLET_ADJUST));
        billingRepository.findByInterviewId(interviewId)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.CALL_BILLING_NOT_FOUND));
        billingService.trySettle(interviewId, true);
        return inTransaction(() -> {
            InterviewCallBilling billing = billingRepository.findByInterviewId(interviewId).orElseThrow();
            auditService.record(actor, "PAYMENT_CALL_BILLING_SETTLE", "INTERVIEW_CALL_BILLING", billing.getId(), Map.of(),
                    Map.of("status", billing.getStatus().name(), "chargedMinutes", billing.getChargedMinutes(),
                            "shortfallMinutes", billing.getShortfallMinutes()));
            return CallBillingResponse.from(billing);
        });
    }

    /** Thống kê sandbox: doanh thu = tiền VNPay thực nhận, theo ngày / gói / loại mua; số công ty theo gói; lượt dùng hạn mức. */
    @Transactional(readOnly = true)
    public PaymentStatsResponse stats(Instant from, Instant to) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        Instant end = to == null ? clock.instant() : to;
        Instant start = from == null ? end.minus(30, ChronoUnit.DAYS) : from;
        Instant now = clock.instant();
        return buildStats(start, end, now, null);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public PaymentStatsResponse dashboardStats(java.time.LocalDate from, java.time.LocalDate to, DashboardPeriod.GroupBy groupBy) {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        Instant now = clock.instant();
        var period = DashboardPeriod.resolve(from, to, groupBy, now);
        return buildStats(period.fromInclusive(), period.toExclusive(), now, period);
    }

    private PaymentStatsResponse buildStats(Instant start, Instant end, Instant now, DashboardPeriod period) {
        var days = orderRepository.sumRevenueByDay(start, end).stream()
                .map(row -> new PaymentStatsResponse.DailyRevenue(row.getDay(), row.getOrders(), row.getRevenue())).toList();
        var sales = orderRepository.sumRevenueByPlan(start, end).stream()
                .map(row -> new PaymentStatsResponse.PlanRevenue(row.getPlanCode(), row.getPurchaseType(),
                        row.getOrders(), row.getRevenue(), row.getDiscount(), row.getCredit())).toList();
        var companies = subscriptionRepository.countActiveByPlan(now).stream()
                .map(row -> new PaymentStatsResponse.PlanCompanies(row.getPlanCode(), row.getCompanies())).toList();
        return PaymentStatsResponse.builder()
                .label("Doanh thu sandbox mô phỏng").from(start).to(end)
                .revenueByDay(days).revenueByPlan(sales).companiesByPlan(companies)
                .revenueVnd(days.stream().mapToLong(PaymentStatsResponse.DailyRevenue::revenue).sum())
                .ordersNeedingAttentionNow(orderRepository.count(AdminPaymentOrderFilterRequest.attentionQueue()))
                .planPerformance(planPerformance(sales, companies))
                .revenueSeries(period == null ? null : period.series(days.stream().collect(Collectors.toMap(
                        row -> period.bucketStart(java.time.LocalDate.parse(row.day())),
                        PaymentStatsResponse.DailyRevenue::revenue, Long::sum))))
                .ordersByStatus(orderRepository.countByStatus(start, end).stream()
                        .map(row -> new PaymentStatsResponse.StatusCount(row.getStatus(), row.getOrders()))
                        .toList())
                .usageByFeature(usageRepository.sumByFeature(start, end).stream()
                        .map(row -> new PaymentStatsResponse.FeatureUsage(row.getFeature(), row.getUses(), row.getQuantity()))
                        .toList())
                .current(new PaymentStatsResponse.Current(
                        subscriptionRepository.countByStatusAndEndsAtAfter(SubscriptionStatus.ACTIVE, now),
                        subscriptionRepository.countByStatusAndEndsAtBetween(SubscriptionStatus.ACTIVE, now,
                                now.plus(7, ChronoUnit.DAYS)),
                        billingRepository.sumAllReserved(),
                        postRepository.countByFeaturedUntilAfter(now),
                        billingRepository.countByShortfallMinutesGreaterThan(0)))
                .build();
    }

    private List<PaymentStatsResponse.PlanPerformance> planPerformance(List<PaymentStatsResponse.PlanRevenue> sales,
                                                                     List<PaymentStatsResponse.PlanCompanies> companies) {
        var names = new java.util.LinkedHashMap<String, String>();
        for (var plan : planRepository.findAllByActiveTrueOrderBySortOrderAscIdAsc()) {
            if (!plan.isFree()) names.put(plan.getCode(), plan.getName());
        }
        Map<String, Long> orders = new java.util.HashMap<>();
        Map<String, Long> revenue = new java.util.HashMap<>();
        for (var sale : sales) {
            names.putIfAbsent(sale.planCode(),
                    sale.planCode() == null ? "Giao dịch chưa gắn gói" : sale.planCode());
            orders.merge(sale.planCode(), sale.orders(), Long::sum);
            revenue.merge(sale.planCode(), sale.revenue(), Long::sum);
        }
        Map<String, Long> active = new java.util.HashMap<>();
        for (var plan : companies) {
            names.putIfAbsent(plan.planCode(), plan.planCode());
            active.put(plan.planCode(), plan.companies());
        }
        return names.entrySet().stream().map(plan -> new PaymentStatsResponse.PlanPerformance(
                plan.getKey(), plan.getValue(), orders.getOrDefault(plan.getKey(), 0L),
                revenue.getOrDefault(plan.getKey(), 0L), active.getOrDefault(plan.getKey(), 0L))).toList();
    }

    /** Đối soát: đơn SUCCESS ↔ đăng ký, lượt dùng ↔ kỳ đăng / kỳ nổi bật / phút gọi, đăng ký quá hạn mà job chưa xử lý. */
    @Transactional(readOnly = true)
    public PaymentReconciliationResponse reconciliation() {
        access.requireAdmin(PaymentPermission.PAYMENT_ADMIN_READ);
        return PaymentReconciliationResponse.builder()
                .successOrdersWithoutSubscription(orderRepository.findSuccessCodesWithoutSubscription())
                .publicationsWithoutUsage(publicationRepository.findIdsWithoutUsage())
                .featuredWithoutUsage(featuredRepository.findIdsWithoutUsage())
                .minuteUsageMismatch(billingRepository.findIdsWithMinuteUsageMismatch())
                .activeButExpired(subscriptionRepository.findDueToExpire(clock.instant().minus(1, ChronoUnit.HOURS),
                        PageRequest.of(0, RECONCILE_LIMIT)))
                .build();
    }

    private Map<Long, String> companyNames(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        return companyRepository.findAllById(ids.stream().distinct().toList()).stream()
                .filter(company -> company.getName() != null)
                .collect(Collectors.toMap(Company::getId, Company::getName, (a, b) -> a));
    }

    private <T> T inTransaction(java.util.function.Supplier<T> work) {
        return new TransactionTemplate(transactionManager).execute(status -> work.get());
    }
}

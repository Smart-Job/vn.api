package org.backend.payment.service;

import org.backend.dashboard.DashboardPeriod.GroupBy;
import org.backend.payment.dto.response.PaymentStatsResponse.PlanPerformance;
import org.backend.payment.entity.SubscriptionPlan;
import org.backend.payment.repository.*;
import org.backend.role.service.AdminAccessPolicy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminDashboardFinanceTest {
    @Mock Clock clock;
    @Mock AdminAccessPolicy access;
    @Mock PaymentOrderRepository orders;
    @Mock SubscriptionPlanRepository plans;
    @Mock CompanySubscriptionRepository subscriptions;
    @Mock SubscriptionUsageRepository usage;
    @Mock InterviewCallBillingRepository minutes;
    @Mock org.backend.post.repository.EmployerPostRepository posts;
    @InjectMocks AdminPaymentService payments;

    @Test void calendarRevenueIncludesEmptyMonthsAndKeepsUnsoldAndHistoricalPlans() {
        Instant now = Instant.parse("2026-11-08T01:00:00Z");
        when(clock.instant()).thenReturn(now);
        Instant start = Instant.parse("2026-08-30T17:00:00Z");
        Instant end = Instant.parse("2026-10-01T17:00:00Z");
        var day = mock(PaymentOrderRepository.DailyRevenue.class);
        when(day.getDay()).thenReturn("2026-08-31");
        when(day.getRevenue()).thenReturn(200000L);
        when(orders.sumRevenueByDay(start, end)).thenReturn(List.of(day));
        var sale = mock(PaymentOrderRepository.PlanRevenue.class);
        when(sale.getPlanCode()).thenReturn("OLD");
        when(sale.getRevenue()).thenReturn(150000L);
        when(sale.getOrders()).thenReturn(2L);
        var legacy = mock(PaymentOrderRepository.PlanRevenue.class);
        when(legacy.getRevenue()).thenReturn(50000L);
        when(legacy.getOrders()).thenReturn(1L);
        when(orders.sumRevenueByPlan(start, end)).thenReturn(List.of(sale, legacy));
        when(plans.findAllByActiveTrueOrderBySortOrderAscIdAsc()).thenReturn(List.of(
                SubscriptionPlan.builder().code("VIP").name("VIP mới").build()));
        var active = mock(CompanySubscriptionRepository.PlanCompanies.class);
        when(active.getPlanCode()).thenReturn("OLD");
        when(active.getCompanies()).thenReturn(1L);
        when(subscriptions.countActiveByPlan(now)).thenReturn(List.of(active));

        var data = payments.dashboardStats(LocalDate.parse("2026-08-31"), LocalDate.parse("2026-10-01"), GroupBy.MONTH);
        assertEquals(200000L, data.getRevenueVnd());
        assertEquals(List.of(200000L, 0L, 0L), data.getRevenueSeries().stream().map(p -> p.count()).toList());
        assertEquals(LocalDate.parse("2026-08-31"), data.getRevenueSeries().get(0).bucketStart());
        assertEquals(LocalDate.parse("2026-10-02"), data.getRevenueSeries().get(2).bucketEndExclusive());
        assertEquals(List.of(new PlanPerformance("VIP", "VIP mới", 0, 0, 0),
                new PlanPerformance("OLD", "OLD", 2, 150000, 1),
                new PlanPerformance(null, "Giao dịch chưa gắn gói", 1, 50000, 0)), data.getPlanPerformance());
        assertEquals(data.getRevenueVnd(), data.getPlanPerformance().stream().mapToLong(PlanPerformance::revenueVnd).sum());
    }
}

package org.backend.payment.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SubscriptionMathTest {

    @Test
    void multiMonthDiscount() {
        long list = SubscriptionMath.listAmount(299_000, 6);
        assertEquals(1_794_000, list);
        assertEquals(179_400, SubscriptionMath.discountAmount(list, 10));
        assertEquals(1_614_600, SubscriptionMath.payable(list, 179_400, 0, 10_000));
    }

    @Test
    void upgradeCreditIsRemainingShareRoundedDownToThousand() {
        Instant start = Instant.parse("2026-11-04T17:00:00Z");
        Instant end = start.plusSeconds(30L * 86_400);
        Instant now = start.plusSeconds(10L * 86_400);
        // 299.000 × 20/30 = 199.333 → 199.000
        long credit = SubscriptionMath.remainingCredit(299_000, start, end, now);
        assertEquals(199_000, credit);
        assertEquals(500_000, SubscriptionMath.payable(699_000, 0, credit, 10_000));
    }

    @Test
    void creditIsZeroWhenExpiredOrFreeAndPayableHasFloor() {
        Instant start = Instant.parse("2026-11-01T00:00:00Z");
        Instant end = Instant.parse("2026-12-01T00:00:00Z");
        assertEquals(0, SubscriptionMath.remainingCredit(299_000, start, end, end));
        assertEquals(0, SubscriptionMath.remainingCredit(0, start, end, start));
        assertEquals(299_000, SubscriptionMath.remainingCredit(299_000, start, end, start.minusSeconds(60)));
        assertEquals(10_000, SubscriptionMath.payable(299_000, 0, 295_000, 10_000));
    }

    @Test
    void paidCycleIsAnchoredAtStartAndCappedAtEnd() {
        // 05/11 10:00 giờ VN
        Instant start = Instant.parse("2026-11-05T03:00:00Z");
        Instant end = SubscriptionMath.plusMonths(start, 3);
        assertEquals(Instant.parse("2027-02-05T03:00:00Z"), end);

        SubscriptionMath.Cycle first = SubscriptionMath.paidCycle(start, end, Instant.parse("2026-11-20T00:00:00Z"));
        assertEquals(start, first.start());
        assertEquals(Instant.parse("2026-12-05T03:00:00Z"), first.end());

        SubscriptionMath.Cycle second = SubscriptionMath.paidCycle(start, end, Instant.parse("2026-12-05T03:00:00Z"));
        assertEquals(Instant.parse("2026-12-05T03:00:00Z"), second.start());
        assertEquals(Instant.parse("2027-01-05T03:00:00Z"), second.end());

        // Gói được tặng 10 ngày: chu kỳ không vượt ngày hết hạn
        Instant shortEnd = start.plusSeconds(10L * 86_400);
        assertEquals(shortEnd, SubscriptionMath.paidCycle(start, shortEnd, start.plusSeconds(3600)).end());
    }

    @Test
    void endOfMonthAnchorStaysOnMonthEnd() {
        // 31/01 giờ VN → 28/02 → 31/03
        Instant start = Instant.parse("2027-01-30T17:00:00Z");
        Instant end = SubscriptionMath.plusMonths(start, 3);
        SubscriptionMath.Cycle march = SubscriptionMath.paidCycle(start, end, Instant.parse("2027-03-10T00:00:00Z"));
        assertEquals(Instant.parse("2027-02-27T17:00:00Z"), march.start());
        assertEquals(Instant.parse("2027-03-30T17:00:00Z"), march.end());
    }

    @Test
    void freeCycleIsVietnamCalendarMonth() {
        // 30/11 20:00 UTC = 01/12 03:00 giờ VN → chu kỳ tháng 12
        SubscriptionMath.Cycle cycle = SubscriptionMath.calendarCycle(Instant.parse("2026-11-30T20:00:00Z"));
        assertEquals(Instant.parse("2026-11-30T17:00:00Z"), cycle.start());
        assertEquals(Instant.parse("2026-12-31T17:00:00Z"), cycle.end());
    }
}

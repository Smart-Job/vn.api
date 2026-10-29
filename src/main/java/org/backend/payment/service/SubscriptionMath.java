package org.backend.payment.service;

import org.backend.payment.config.PaymentClockConfig;

import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;

/** Tính giá, bù trừ khi nâng cấp và chu kỳ hạn mức (vip-subscription-design.md §2, §3.1). Hàm thuần để test. */
public final class SubscriptionMath {
    public static final long CREDIT_ROUNDING = 1_000;

    private SubscriptionMath() {
    }

    public record Cycle(Instant start, Instant end) {
    }

    public static long listAmount(long monthlyPrice, int months) {
        return monthlyPrice * months;
    }

    public static long discountAmount(long listAmount, int discountPercent) {
        return listAmount * discountPercent / 100;
    }

    /**
     * Giá trị còn lại của gói đang chạy: {@code amountPaid × (endsAt − now) / (endsAt − startsAt)}, làm tròn xuống 1.000đ.
     */
    public static long remainingCredit(long amountPaid, Instant startsAt, Instant endsAt, Instant now) {
        if (amountPaid <= 0 || !endsAt.isAfter(now)) return 0;
        long total = Duration.between(startsAt, endsAt).toSeconds();
        if (total <= 0) return 0;
        long remaining = Duration.between(now.isAfter(startsAt) ? now : startsAt, endsAt).toSeconds();
        long credit = (long) ((double) amountPaid * remaining / total);
        return credit / CREDIT_ROUNDING * CREDIT_ROUNDING;
    }

    /** Số phải trả, không thấp hơn mức tối thiểu của cổng. */
    public static long payable(long listAmount, long discountAmount, long creditAmount, long minimum) {
        return Math.max(listAmount - discountAmount - creditAmount, minimum);
    }

    public static Instant plusMonths(Instant from, int months) {
        return from.atZone(PaymentClockConfig.VIETNAM).plusMonths(months).toInstant();
    }

    /** Chu kỳ tháng chứa {@code now}, tính từ ngày bắt đầu gói, không vượt quá ngày hết hạn gói. */
    public static Cycle paidCycle(Instant startsAt, Instant endsAt, Instant now) {
        ZonedDateTime anchor = startsAt.atZone(PaymentClockConfig.VIETNAM);
        int n = 0;
        while (!anchor.plusMonths(n + 1L).toInstant().isAfter(now)) n++;
        // Luôn cộng từ mốc gốc: bắt đầu 31/01 thì các mốc là 28/02, 31/03 (không trôi về 28/03).
        Instant start = anchor.plusMonths(n).toInstant();
        Instant end = anchor.plusMonths(n + 1L).toInstant();
        return new Cycle(start, end.isAfter(endsAt) ? endsAt : end);
    }

    /** Gói Miễn phí: theo tháng dương lịch, giờ Việt Nam. */
    public static Cycle calendarCycle(Instant now) {
        ZonedDateTime start = now.atZone(PaymentClockConfig.VIETNAM).withDayOfMonth(1).toLocalDate()
                .atStartOfDay(PaymentClockConfig.VIETNAM);
        return new Cycle(start.toInstant(), start.plusMonths(1).toInstant());
    }
}

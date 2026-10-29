package org.backend.payment.job;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.payment.service.CallMinuteBillingService;
import org.backend.payment.service.PaymentNotificationService;
import org.backend.payment.service.PaymentReconcileService;
import org.backend.payment.service.SubscriptionService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Đối soát đơn mua gói (QueryDR / hết hạn), hết hạn gói, quyết toán phút gọi còn treo và email nhắc hạn. Chạy một instance; mỗi phần
 * bắt lỗi riêng để một phần hỏng không chặn phần khác (giống {@code InterviewScheduler}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentReconcileJob {
    private final PaymentReconcileService reconcileService;
    private final CallMinuteBillingService billingService;
    private final PaymentNotificationService notificationService;
    private final SubscriptionService subscriptionService;

    @Scheduled(fixedDelayString = "${app.payment.reconcile-interval:5m}",
            initialDelayString = "${app.payment.reconcile-interval:5m}")
    public void run() {
        try {
            reconcileService.reconcileDue();
        } catch (RuntimeException exception) {
            log.error("Payment reconcile job failed", exception);
        }
        try {
            notificationService.sendSubscriptionExpired(subscriptionService.expireDue());
        } catch (RuntimeException exception) {
            log.error("Subscription expiry job failed", exception);
        }
        try {
            billingService.settleDue();
        } catch (RuntimeException exception) {
            log.error("Call minute settlement job failed", exception);
        }
        try {
            notificationService.sendDueNotifications();
        } catch (RuntimeException exception) {
            log.error("Payment notification job failed", exception);
        }
    }
}

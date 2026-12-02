package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import org.backend.payment.config.PaymentProperties;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.repository.PaymentOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
@RequiredArgsConstructor
public class PaymentReconcileOrderService {
    private static final int MAX_ATTEMPTS_BEFORE_ALERT = 12;

    private final PaymentOrderRepository orderRepository;
    private final PaymentProperties properties;

    @Transactional
    public void markQueried(String code, GatewayResultType type, Instant now) {
        PaymentOrder order = orderRepository.findByCodeForUpdate(code).orElse(null);
        if (order == null || order.getStatus() != PaymentOrderStatus.PENDING) return;
        order.setLastQueriedAt(now);
        order.setQueryAttempts(order.getQueryAttempts() + 1);
        boolean pastGrace = now.isAfter(order.getExpiresAt().plus(properties.getExpiryGraceMinutes(), ChronoUnit.MINUTES));
        if (type == GatewayResultType.NOT_FOUND && pastGrace) {
            order.setNotFoundCount(order.getNotFoundCount() + 1);
            if (order.getNotFoundCount() >= properties.getNotFoundConfirmations()) {
                order.setStatus(PaymentOrderStatus.EXPIRED);
                order.setFinishedAt(now);
                order.setCompletedBy(PaymentCompletionSource.SYSTEM);
            }
        }
        if (type == GatewayResultType.QUERY_ERROR && pastGrace
                && order.getQueryAttempts() >= MAX_ATTEMPTS_BEFORE_ALERT && order.getReviewRequiredAt() == null) {
            // Giữ PENDING (không suy ra thất bại), chỉ đưa vào danh sách admin cần kiểm tra.
            order.setReviewRequiredAt(now);
            order.setReviewReason("QueryDR unreachable after " + order.getQueryAttempts() + " attempts");
        }
        orderRepository.saveAndFlush(order);
    }
}

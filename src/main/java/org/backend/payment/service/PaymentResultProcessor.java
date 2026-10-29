package org.backend.payment.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.event.PaymentSucceededEvent;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.repository.PaymentOrderRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

/**
 * Áp kết quả thanh toán vào đơn — dùng chung cho IPN, QueryDR, Return, MOCK (plan v2 §2.1). Khóa đơn rồi mới khóa
 * company / đăng ký; đơn đã SUCCESS không bao giờ kích hoạt gói lần hai, và không bao giờ bị kéo ngược về thất bại.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentResultProcessor {
    private final PaymentOrderRepository orderRepository;
    private final SubscriptionService subscriptionService;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public enum Outcome {
        CONFIRMED,
        ALREADY_CONFIRMED,
        ORDER_NOT_FOUND,
        INVALID_AMOUNT,
        INVALID_MERCHANT,
        IGNORED
    }

    @Transactional
    public Outcome apply(GatewayPaymentResult result, PaymentCompletionSource source, PaymentGatewayType gateway,
                         String expectedMerchant) {
        if (result == null || !StringUtils.hasText(result.orderCode())) return Outcome.ORDER_NOT_FOUND;
        PaymentOrder order = orderRepository.findByCodeForUpdate(result.orderCode()).orElse(null);
        if (order == null || order.getGateway() != gateway) return Outcome.ORDER_NOT_FOUND;
        if (expectedMerchant != null && result.merchantCode() != null && !expectedMerchant.equals(result.merchantCode())) {
            return Outcome.INVALID_MERCHANT;
        }
        if (result.amountVnd() != null && !Objects.equals(result.amountVnd(), order.getAmountVnd())) {
            log.warn("Payment {} amount mismatch: gateway {} vs order {}", order.getCode(), result.amountVnd(),
                    order.getAmountVnd());
            return Outcome.INVALID_AMOUNT;
        }
        Instant now = clock.instant();
        return switch (result.type()) {
            case SUCCESS -> success(order, result, source, now);
            case FAILED -> failed(order, result, source, now);
            case REVIEW_REQUIRED -> review(order, result, source, now, "Gateway result needs review: "
                    + result.transactionStatus() + "/" + result.responseCode());
            default -> Outcome.IGNORED;
        };
    }

    private Outcome success(PaymentOrder order, GatewayPaymentResult result, PaymentCompletionSource source, Instant now) {
        if (order.getStatus() == PaymentOrderStatus.SUCCESS) return Outcome.ALREADY_CONFIRMED;
        if (StringUtils.hasText(result.gatewayTxnNo()) && !"0".equals(result.gatewayTxnNo())
                && orderRepository.existsByGatewayTxnNoAndStatusAndIdNot(result.gatewayTxnNo(),
                PaymentOrderStatus.SUCCESS, order.getId())) {
            return review(order, result, source, now, "Gateway transaction already linked to another order");
        }
        PaymentOrderStatus previous = order.getStatus();
        copy(order, result, source);
        order.setStatus(PaymentOrderStatus.SUCCESS);
        order.setPaidAt(now);
        order.setFinishedAt(now);
        if (previous != PaymentOrderStatus.PENDING || order.getCancelRequestedAt() != null) {
            // Khách đã bị trừ tiền thật: vẫn kích hoạt gói, để lại dấu vết cho admin.
            order.setNote("Paid after " + previous + (order.getCancelRequestedAt() != null ? " (cancel requested)" : ""));
        }
        orderRepository.saveAndFlush(order);
        subscriptionService.activate(order);
        orderRepository.saveAndFlush(order);
        events.publishEvent(new PaymentSucceededEvent(order.getId()));
        return Outcome.CONFIRMED;
    }

    private Outcome failed(PaymentOrder order, GatewayPaymentResult result, PaymentCompletionSource source, Instant now) {
        if (order.getStatus() == PaymentOrderStatus.SUCCESS || order.getStatus() == PaymentOrderStatus.FAILED) {
            return Outcome.ALREADY_CONFIRMED;
        }
        if (order.getStatus() == PaymentOrderStatus.REVIEW_REQUIRED) return Outcome.ALREADY_CONFIRMED;
        copy(order, result, source);
        order.setStatus(PaymentOrderStatus.FAILED);
        order.setFinishedAt(now);
        orderRepository.saveAndFlush(order);
        return Outcome.CONFIRMED;
    }

    private Outcome review(PaymentOrder order, GatewayPaymentResult result, PaymentCompletionSource source, Instant now,
                           String reason) {
        copy(order, result, source);
        order.setReviewRequiredAt(now);
        order.setReviewReason(SubscriptionService.truncate(reason, 255));
        if (order.getStatus() != PaymentOrderStatus.SUCCESS) order.setStatus(PaymentOrderStatus.REVIEW_REQUIRED);
        orderRepository.saveAndFlush(order);
        log.warn("Payment {} requires review: {}", order.getCode(), reason);
        return Outcome.CONFIRMED;
    }

    private static void copy(PaymentOrder order, GatewayPaymentResult result, PaymentCompletionSource source) {
        if (StringUtils.hasText(result.gatewayTxnNo())) order.setGatewayTxnNo(result.gatewayTxnNo());
        if (StringUtils.hasText(result.bankCode())) order.setBankCode(result.bankCode());
        if (StringUtils.hasText(result.cardType())) order.setCardType(result.cardType());
        if (StringUtils.hasText(result.responseCode())) order.setResponseCode(result.responseCode());
        if (StringUtils.hasText(result.transactionStatus())) order.setTransactionStatus(result.transactionStatus());
        if (StringUtils.hasText(result.payDate())) order.setGatewayPayDate(result.payDate());
        order.setCompletedBy(source);
    }
}

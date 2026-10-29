package org.backend.payment.service;

import org.backend.payment.entity.PaymentOrder;
import org.backend.payment.enums.GatewayResultType;
import org.backend.payment.enums.PaymentCompletionSource;
import org.backend.payment.enums.PaymentGatewayType;
import org.backend.payment.enums.PaymentOrderStatus;
import org.backend.payment.enums.PurchaseType;
import org.backend.payment.event.PaymentSucceededEvent;
import org.backend.payment.gateway.GatewayPaymentResult;
import org.backend.payment.repository.PaymentOrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PaymentResultProcessorTest {
    private static final Instant NOW = Instant.parse("2026-11-05T03:00:00Z");

    private final PaymentOrderRepository orders = mock(PaymentOrderRepository.class);
    private final SubscriptionService subscriptionService = mock(SubscriptionService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private PaymentResultProcessor processor;
    private PaymentOrder order;

    @BeforeEach
    void setUp() {
        processor = new PaymentResultProcessor(orders, subscriptionService, events, Clock.fixed(NOW, ZoneOffset.UTC));
        order = PaymentOrder.builder().id(1L).code("SH1").companyId(3L).createdByUserId(7L)
                .planId(2L).planCode("VIP").planName("VIP").months(1).purchaseType(PurchaseType.NEW)
                .listAmount(500000L).amountVnd(500000L)
                .gateway(PaymentGatewayType.VNPAY).status(PaymentOrderStatus.PENDING).expiresAt(NOW.plusSeconds(900)).build();
        when(orders.findByCodeForUpdate("SH1")).thenReturn(Optional.of(order));
        when(orders.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static GatewayPaymentResult result(GatewayResultType type, Long amount, String txnNo) {
        return new GatewayPaymentResult("SH1", "TMN00001", type, amount, txnNo, "NCB", "ATM", "00", "00", "20261105100000", null);
    }

    private PaymentResultProcessor.Outcome apply(GatewayPaymentResult result) {
        return processor.apply(result, PaymentCompletionSource.IPN, PaymentGatewayType.VNPAY, "TMN00001");
    }

    @Test
    void firstSuccessActivatesSubscriptionOnce() {
        assertEquals(PaymentResultProcessor.Outcome.CONFIRMED, apply(result(GatewayResultType.SUCCESS, 500000L, "14000001")));
        assertEquals(PaymentOrderStatus.SUCCESS, order.getStatus());
        assertNotNull(order.getPaidAt());
        verify(subscriptionService).activate(order);
        verify(events).publishEvent(new PaymentSucceededEvent(1L));
    }

    @Test
    void duplicateSuccessIsAlreadyConfirmedWithoutActivation() {
        order.setStatus(PaymentOrderStatus.SUCCESS);
        assertEquals(PaymentResultProcessor.Outcome.ALREADY_CONFIRMED, apply(result(GatewayResultType.SUCCESS, 500000L, "14000001")));
        verify(subscriptionService, never()).activate(any());
    }

    @Test
    void amountMismatchDoesNotChangeOrder() {
        assertEquals(PaymentResultProcessor.Outcome.INVALID_AMOUNT, apply(result(GatewayResultType.SUCCESS, 1000L, "14000001")));
        assertEquals(PaymentOrderStatus.PENDING, order.getStatus());
    }

    @Test
    void wrongMerchantOrGatewayIsRejected() {
        GatewayPaymentResult other = new GatewayPaymentResult("SH1", "OTHER", GatewayResultType.SUCCESS, 500000L, "1",
                null, null, "00", "00", null, null);
        assertEquals(PaymentResultProcessor.Outcome.INVALID_MERCHANT, apply(other));
        assertEquals(PaymentResultProcessor.Outcome.ORDER_NOT_FOUND,
                processor.apply(result(GatewayResultType.SUCCESS, 500000L, "1"), PaymentCompletionSource.MOCK, PaymentGatewayType.MOCK, null));
    }

    @Test
    void failureDoesNotOverrideSuccessAndLateSuccessStillActivates() {
        assertEquals(PaymentResultProcessor.Outcome.CONFIRMED, apply(result(GatewayResultType.FAILED, 500000L, null)));
        assertEquals(PaymentOrderStatus.FAILED, order.getStatus());

        order.setStatus(PaymentOrderStatus.EXPIRED);
        order.setCancelRequestedAt(NOW);
        assertEquals(PaymentResultProcessor.Outcome.CONFIRMED, apply(result(GatewayResultType.SUCCESS, 500000L, "14000002")));
        assertEquals(PaymentOrderStatus.SUCCESS, order.getStatus());
        assertNotNull(order.getNote());

        assertEquals(PaymentResultProcessor.Outcome.ALREADY_CONFIRMED, apply(result(GatewayResultType.FAILED, 500000L, null)));
        assertEquals(PaymentOrderStatus.SUCCESS, order.getStatus());
    }

    @Test
    void suspiciousResultGoesToReviewWithoutActivation() {
        assertEquals(PaymentResultProcessor.Outcome.CONFIRMED, apply(result(GatewayResultType.REVIEW_REQUIRED, 500000L, "1")));
        assertEquals(PaymentOrderStatus.REVIEW_REQUIRED, order.getStatus());
        verify(subscriptionService, never()).activate(any());
    }

    @Test
    void transactionNumberReusedByAnotherSuccessfulOrderNeedsReview() {
        when(orders.existsByGatewayTxnNoAndStatusAndIdNot("14000001", PaymentOrderStatus.SUCCESS, 1L)).thenReturn(true);
        apply(result(GatewayResultType.SUCCESS, 500000L, "14000001"));
        assertEquals(PaymentOrderStatus.REVIEW_REQUIRED, order.getStatus());
        verify(subscriptionService, never()).activate(any());
    }

    @Test
    void pendingResultIsIgnored() {
        assertEquals(PaymentResultProcessor.Outcome.IGNORED, apply(result(GatewayResultType.PENDING, 500000L, null)));
        assertEquals(PaymentOrderStatus.PENDING, order.getStatus());
    }
}

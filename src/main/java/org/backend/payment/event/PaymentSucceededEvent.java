package org.backend.payment.event;

/** Đơn mua gói vừa chuyển SUCCESS và đã kích hoạt gói; listener gửi email sau commit. */
public record PaymentSucceededEvent(Long orderId) {
}

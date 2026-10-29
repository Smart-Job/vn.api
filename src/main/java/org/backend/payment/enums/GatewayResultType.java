package org.backend.payment.enums;

/** Kết quả thanh toán đã diễn giải từ cổng (bảng 2.1a của plan v2). */
public enum GatewayResultType {
    SUCCESS,
    FAILED,
    PENDING,
    NOT_FOUND,
    REVIEW_REQUIRED,
    QUERY_ERROR
}

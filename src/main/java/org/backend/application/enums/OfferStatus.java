package org.backend.application.enums;

/**
 * Trạng thái đề nghị làm việc. Đề nghị chỉ chờ phản hồi khi {@code SENT}; hết hạn không phải trạng thái riêng mà
 * suy ra từ {@code expiresAt} (NTD gửi lại với hạn mới là được).
 */
public enum OfferStatus {
    SENT,
    ACCEPTED,
    DECLINED,
    /** Đơn rời OFFER mà ứng viên chưa phản hồi: NTD từ chối đơn hoặc ứng viên rút hồ sơ. */
    CANCELLED
}

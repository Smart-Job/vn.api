package org.backend.payment.permissions;

import lombok.Getter;
import org.backend.permission.permissions.AppPermission;

@Getter
public enum PaymentPermission implements AppPermission {
    PAYMENT_ADMIN_READ("payment_admin_read"),
    PAYMENT_ADMIN_CATALOG_MANAGE("payment_admin_catalog_manage"),
    /** Tên giữ từ bản ví (đã seed trên DB); nay là: tặng / gia hạn gói, kiểm tra lại đơn, quyết toán phút tay. */
    PAYMENT_ADMIN_WALLET_ADJUST("payment_admin_wallet_adjust");

    private final String value;

    PaymentPermission(String value) {
        this.value = value;
    }
}

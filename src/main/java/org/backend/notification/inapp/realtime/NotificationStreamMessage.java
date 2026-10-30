package org.backend.notification.inapp.realtime;

/**
 * Một event SSE gửi cho một người. Cũng là nội dung đi qua Redis khi bật fan-out, nên {@code data} phải
 * serialize được bằng Jackson.
 */
public record NotificationStreamMessage(Long userId, String event, Object data) {

    /** Thông báo mới: data = {@code {notification, unreadCount}}. */
    public static final String EVENT_NOTIFICATION = "notification";
    /** Số chưa đọc đổi (đọc / đọc hết / xóa ở tab khác): data = {@code {unreadCount}}. */
    public static final String EVENT_UNREAD_COUNT = "unread-count";
    /** Gửi ngay khi mở kết nối: data = {@code {unreadCount}}. */
    public static final String EVENT_CONNECTED = "connected";
}

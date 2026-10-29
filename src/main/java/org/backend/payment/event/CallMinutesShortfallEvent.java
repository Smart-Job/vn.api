package org.backend.payment.event;

/** Quyết toán một buổi gọi lố quá số phút còn lại; email nhắc NTD sau commit. */
public record CallMinutesShortfallEvent(Long interviewId, int billedMinutes, int shortfallMinutes) {
}

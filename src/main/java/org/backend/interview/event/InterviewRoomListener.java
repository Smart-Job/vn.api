package org.backend.interview.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.service.InterviewCallService;
import org.backend.payment.service.CallMinuteBillingService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.EnumSet;
import java.util.Set;

/**
 * Sau commit: kết thúc + vô hiệu phòng VideoSDK không còn dùng, đối soát số liệu gọi khi buổi kết thúc (IR-51), rồi
 * quyết toán phút gọi nếu buổi đã xong (job thanh toán thử lại nếu bước này lỗi).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InterviewRoomListener {
    private static final Set<InterviewAction> SETTLE_ACTIONS = EnumSet.of(InterviewAction.ENDED,
            InterviewAction.CANCELLED, InterviewAction.DECLINED, InterviewAction.RESCHEDULED);

    private final InterviewCallService callService;
    private final CallMinuteBillingService callMinuteBillingService;

    @Async
    @TransactionalEventListener
    public void handle(InterviewEvent event) {
        try {
            callService.closeRooms(event.roomIdsToClose());
            if (event.action() == InterviewAction.ENDED) callService.syncCallStats(event.interviewId());
        } catch (RuntimeException exception) {
            log.error("Cannot close VideoSDK rooms of interview {}", event.interviewId(), exception);
        }
        if (!SETTLE_ACTIONS.contains(event.action())) return;
        try {
            callMinuteBillingService.trySettle(event.interviewId(), false);
        } catch (RuntimeException exception) {
            log.error("Cannot settle call minutes of interview {}, the payment job will retry", event.interviewId(), exception);
        }
    }
}

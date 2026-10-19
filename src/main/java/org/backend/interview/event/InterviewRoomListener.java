package org.backend.interview.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.service.InterviewCallService;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sau commit: kết thúc + vô hiệu phòng VideoSDK không còn dùng, đối soát số liệu gọi khi buổi kết thúc (IR-51).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InterviewRoomListener {
    private final InterviewCallService callService;

    @Async
    @TransactionalEventListener
    public void handle(InterviewEvent event) {
        try {
            callService.closeRooms(event.roomIdsToClose());
            if (event.action() == InterviewAction.ENDED) callService.syncCallStats(event.interviewId());
        } catch (RuntimeException exception) {
            log.error("Cannot close VideoSDK rooms of interview {}", event.interviewId(), exception);
        }
    }
}

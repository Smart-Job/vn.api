package org.backend.interview.event;

import org.backend.interview.enums.InterviewAction;

import java.util.List;

/**
 * @param roomIdsToClose phòng VideoSDK cần kết thúc sau commit; mang theo vì khi dời giờ (IR-23) roomId đã bị xóa
 *                       khỏi dòng trước khi listener chạy
 */
public record InterviewEvent(Long interviewId, InterviewAction action, List<String> roomIdsToClose) {

    public InterviewEvent {
        roomIdsToClose = roomIdsToClose == null ? List.of() : List.copyOf(roomIdsToClose);
    }
}

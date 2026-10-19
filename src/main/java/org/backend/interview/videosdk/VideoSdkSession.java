package org.backend.interview.videosdk;

import java.time.Instant;
import java.util.List;

/**
 * Một phiên của phòng VideoSDK lấy từ {@code GET /v2/sessions}. {@code end} null khi phiên chưa kết thúc.
 */
public record VideoSdkSession(String id, Instant start, Instant end, List<Participant> participants) {

    public record Participant(String participantId, List<TimeLog> timelog) {
    }

    public record TimeLog(Instant start, Instant end) {
    }
}

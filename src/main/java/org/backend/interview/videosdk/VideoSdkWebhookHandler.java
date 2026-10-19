package org.backend.interview.videosdk;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewCallEvent;
import org.backend.interview.enums.CallEventType;
import org.backend.interview.repository.InterviewCallEventRepository;
import org.backend.interview.repository.InterviewRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Optional;

/**
 * Ghi nhật ký vào / rời phòng từ webhook VideoSDK. Idempotent; chỉ ghi DB, không gọi ra ngoài; cập nhật
 * {@code interviews} bằng UPDATE trực tiếp nên không làm lệch {@code version}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoSdkWebhookHandler {
    private static final int REASON_MAX_LENGTH = 100;

    private final InterviewRepository interviewRepository;
    private final InterviewCallEventRepository eventRepository;

    @Transactional
    public void handle(JsonNode payload) {
        String type = text(payload.path("webhookType"));
        JsonNode data = payload.path("data");
        String roomId = Optional.ofNullable(text(data.path("meetingId"))).orElse(text(data.path("roomId")));
        if (type == null || roomId == null) return;
        Interview interview = findInterview(roomId);
        if (interview == null) {
            log.info("Ignore VideoSDK webhook {} for unknown room {}", type, roomId);
            return;
        }
        String sessionId = Optional.ofNullable(text(data.path("sessionId"))).orElse(roomId);
        Instant now = Instant.now();
        switch (type) {
            case VideoSdkConstant.WEBHOOK_SESSION_STARTED -> sessionStarted(interview, roomId, sessionId,
                    Optional.ofNullable(VideoSdkClient.parseTime(data.path("start"))).orElse(now));
            case VideoSdkConstant.WEBHOOK_PARTICIPANT_JOINED -> participant(interview, roomId, sessionId,
                    CallEventType.PARTICIPANT_JOINED, text(data.path("participantId")), null, now);
            case VideoSdkConstant.WEBHOOK_PARTICIPANT_LEFT -> participant(interview, roomId, sessionId,
                    CallEventType.PARTICIPANT_LEFT, text(data.path("participantId")), reason(data.path("reason")), now);
            case VideoSdkConstant.WEBHOOK_SESSION_ENDED -> sessionEnded(interview, roomId, sessionId,
                    VideoSdkClient.parseTime(data.path("start")),
                    Optional.ofNullable(VideoSdkClient.parseTime(data.path("end"))).orElse(now), reason(data.path("reason")));
            default -> log.debug("Ignore VideoSDK webhook {}", type);
        }
    }

    /** Phòng hiện tại của buổi, hoặc phòng cũ trước khi đổi giờ (còn trong nhật ký). */
    private Interview findInterview(String roomId) {
        return interviewRepository.findByVideosdkRoomId(roomId)
                .or(() -> eventRepository.findFirstByRoomId(roomId)
                        .flatMap(event -> interviewRepository.findById(event.getInterviewId())))
                .orElse(null);
    }

    private void sessionStarted(Interview interview, String roomId, String sessionId, Instant start) {
        if (eventRepository.existsBySessionIdAndType(sessionId, CallEventType.SESSION_STARTED)) return;
        save(interview, roomId, sessionId, CallEventType.SESSION_STARTED, null, null, start);
        interviewRepository.markCallStarted(interview.getId(), start);
    }

    private void participant(Interview interview, String roomId, String sessionId, CallEventType type,
                             String participantId, String reason, Instant now) {
        Long userId = parseUserId(participantId);
        boolean employer = Objects.equals(userId, interview.getEmployer().getId());
        if (!employer && !Objects.equals(userId, interview.getCandidate().getId())) {
            log.warn("Ignore VideoSDK participant {} not belonging to interview {}", participantId, interview.getId());
            return;
        }
        CallEventType last = eventRepository.findFirstBySessionIdAndParticipantUserIdAndTypeInOrderByOccurredAtDescIdDesc(
                        sessionId, userId, EnumSet.of(CallEventType.PARTICIPANT_JOINED, CallEventType.PARTICIPANT_LEFT))
                .map(InterviewCallEvent::getType).orElse(null);
        if (last == type) return;
        save(interview, roomId, sessionId, type, userId, reason, now);
        if (type == CallEventType.PARTICIPANT_JOINED) {
            if (employer) interviewRepository.markEmployerJoined(interview.getId(), now);
            else interviewRepository.markCandidateJoined(interview.getId(), now);
        }
    }

    private void sessionEnded(Interview interview, String roomId, String sessionId, Instant start, Instant end,
                              String reason) {
        if (eventRepository.existsBySessionIdAndType(sessionId, CallEventType.SESSION_ENDED)) return;
        save(interview, roomId, sessionId, CallEventType.SESSION_ENDED, null, reason, end);
        if (start != null && end.isAfter(start)) {
            interviewRepository.addSessionDuration(interview.getId(), Duration.between(start, end).toSeconds(), end);
        }
        CallIntervals.Attendance attendance = CallIntervals.fromEvents(
                eventRepository.findByInterviewIdOrderByOccurredAtAscIdAsc(interview.getId()),
                interview.getEmployer().getId(), interview.getCandidate().getId());
        interviewRepository.updateAttendance(interview.getId(), attendance.employerSeconds(),
                attendance.candidateSeconds(), attendance.bothSeconds());
    }

    private void save(Interview interview, String roomId, String sessionId, CallEventType type, Long userId,
                      String reason, Instant occurredAt) {
        eventRepository.saveAndFlush(InterviewCallEvent.builder()
                .interviewId(interview.getId()).roomId(roomId).sessionId(sessionId).type(type)
                .participantUserId(userId).reason(reason).occurredAt(occurredAt).createdAt(Instant.now())
                .build());
    }

    private static Long parseUserId(String participantId) {
        try {
            return participantId == null ? null : Long.valueOf(participantId);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    /** {@code reason} có thể là chuỗi hoặc object {@code {code, message}}. */
    private static String reason(JsonNode node) {
        String value = node.isObject()
                ? Optional.ofNullable(text(node.path("message"))).orElse(text(node.path("code")))
                : text(node);
        return value == null || value.length() <= REASON_MAX_LENGTH ? value : value.substring(0, REASON_MAX_LENGTH);
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        String value = node.asText();
        return StringUtils.hasText(value) ? value : null;
    }
}

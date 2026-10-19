package org.backend.interview.videosdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewCallEvent;
import org.backend.interview.enums.CallEventType;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.repository.InterviewCallEventRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoSdkWebhookHandlerTest {
    private final InterviewRepository interviews = mock(InterviewRepository.class);
    private final InterviewCallEventRepository events = mock(InterviewCallEventRepository.class);
    private final VideoSdkWebhookHandler handler = new VideoSdkWebhookHandler(interviews, events);
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        Interview interview = Interview.builder().id(31L).status(InterviewStatus.COMPLETED)
                .employer(User.builder().id(4L).build()).candidate(User.builder().id(7L).build()).build();
        when(interviews.findByVideosdkRoomId("room-1")).thenReturn(Optional.of(interview));
    }

    @Test
    void joinedIsRecordedOnceAndMarksAttendanceWithoutVersion() throws Exception {
        handler.handle(mapper.readTree(payload("participant-joined", "7")));

        ArgumentCaptor<InterviewCallEvent> saved = ArgumentCaptor.forClass(InterviewCallEvent.class);
        verify(events).saveAndFlush(saved.capture());
        assertEquals(CallEventType.PARTICIPANT_JOINED, saved.getValue().getType());
        assertEquals(7L, saved.getValue().getParticipantUserId());
        verify(interviews).markCandidateJoined(eq(31L), any());

        when(events.findFirstBySessionIdAndParticipantUserIdAndTypeInOrderByOccurredAtDescIdDesc(eq("s1"), eq(7L), any()))
                .thenReturn(Optional.of(InterviewCallEvent.builder().type(CallEventType.PARTICIPANT_JOINED).build()));
        handler.handle(mapper.readTree(payload("participant-joined", "7")));
        verify(events).saveAndFlush(any());
    }

    @Test
    void strangersAndUnknownRoomsAreIgnored() throws Exception {
        handler.handle(mapper.readTree(payload("participant-joined", "123")));
        handler.handle(mapper.readTree(payload("participant-joined", "7").replace("room-1", "room-x")));

        verify(events, never()).saveAndFlush(any());
    }

    @Test
    void sessionEndedAddsDurationOnceAndRecomputesAttendance() throws Exception {
        String ended = """
                {"webhookType":"session-ended","data":{"meetingId":"room-1","sessionId":"s1",
                 "start":"2026-10-20T02:00:00Z","end":"2026-10-20T02:20:00Z"}}""";
        when(events.findByInterviewIdOrderByOccurredAtAscIdAsc(31L)).thenReturn(List.of(
                event(CallEventType.PARTICIPANT_JOINED, 4L, "2026-10-20T02:00:00Z"),
                event(CallEventType.PARTICIPANT_JOINED, 7L, "2026-10-20T02:05:00Z"),
                event(CallEventType.SESSION_ENDED, null, "2026-10-20T02:20:00Z")));

        handler.handle(mapper.readTree(ended));

        verify(interviews).addSessionDuration(eq(31L), eq(1200L), eq(Instant.parse("2026-10-20T02:20:00Z")));
        verify(interviews).updateAttendance(31L, 1200L, 900L, 900L);

        when(events.existsBySessionIdAndType("s1", CallEventType.SESSION_ENDED)).thenReturn(true);
        handler.handle(mapper.readTree(ended));
        verify(interviews).addSessionDuration(anyLong(), anyLong(), any());
    }

    private static String payload(String type, String participantId) {
        return "{\"webhookType\":\"" + type + "\",\"data\":{\"meetingId\":\"room-1\",\"sessionId\":\"s1\","
                + "\"participantId\":\"" + participantId + "\"}}";
    }

    private static InterviewCallEvent event(CallEventType type, Long user, String at) {
        return InterviewCallEvent.builder().type(type).participantUserId(user).occurredAt(Instant.parse(at)).build();
    }
}

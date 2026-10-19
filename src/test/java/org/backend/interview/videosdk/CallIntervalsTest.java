package org.backend.interview.videosdk;

import org.backend.interview.entity.InterviewCallEvent;
import org.backend.interview.enums.CallEventType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CallIntervalsTest {
    private static final Instant T0 = Instant.parse("2026-10-20T02:00:00Z");
    private static final long EMPLOYER = 4L;
    private static final long CANDIDATE = 7L;

    @Test
    void attendanceFromWebhookEventsHandlesReconnects() {
        List<InterviewCallEvent> events = List.of(
                event(CallEventType.PARTICIPANT_JOINED, EMPLOYER, 0),
                event(CallEventType.PARTICIPANT_JOINED, CANDIDATE, 5),
                event(CallEventType.PARTICIPANT_LEFT, CANDIDATE, 15),
                event(CallEventType.PARTICIPANT_JOINED, CANDIDATE, 17),
                event(CallEventType.SESSION_ENDED, null, 45));

        CallIntervals.Attendance attendance = CallIntervals.fromEvents(events, EMPLOYER, CANDIDATE);

        assertEquals(45 * 60, attendance.employerSeconds());
        assertEquals((10 + 28) * 60, attendance.candidateSeconds());
        assertEquals((10 + 28) * 60, attendance.bothSeconds());
    }

    @Test
    void openIntervalsAreNotCountedBeforeTheSessionEnds() {
        CallIntervals.Attendance attendance = CallIntervals.fromEvents(List.of(
                event(CallEventType.PARTICIPANT_JOINED, EMPLOYER, 0)), EMPLOYER, CANDIDATE);

        assertEquals(0, attendance.employerSeconds());
    }

    @Test
    void sessionStatsSumSessionsAndOverlaps() {
        VideoSdkSession first = new VideoSdkSession("s1", at(0), at(20), List.of(
                participant(EMPLOYER, log(0, 20)),
                participant(CANDIDATE, log(5, 20)),
                participant(99L, log(0, 20))));
        VideoSdkSession second = new VideoSdkSession("s2", at(22), at(45), List.of(
                participant(EMPLOYER, log(22, 45)),
                participant(CANDIDATE, log(25, 40), log(38, 45))));

        CallIntervals.SessionStats stats = CallIntervals.fromSessions(List.of(first, second), EMPLOYER, CANDIDATE, at(60));

        assertEquals((20 + 23) * 60, stats.durationSeconds());
        assertEquals((20 + 23) * 60, stats.attendance().employerSeconds());
        assertEquals((15 + 20) * 60, stats.attendance().candidateSeconds());
        assertEquals((15 + 20) * 60, stats.attendance().bothSeconds());
        assertEquals(at(0), stats.firstStart());
        assertEquals(at(45), stats.lastEnd());
    }

    @Test
    void unfinishedSessionCountsUntilNow() {
        VideoSdkSession running = new VideoSdkSession("s1", at(0), null, List.of(
                participant(EMPLOYER, new VideoSdkSession.TimeLog(at(0), null))));

        CallIntervals.SessionStats stats = CallIntervals.fromSessions(List.of(running), EMPLOYER, CANDIDATE, at(10));

        assertEquals(600, stats.durationSeconds());
        assertEquals(600, stats.attendance().employerSeconds());
        assertEquals(0, stats.attendance().bothSeconds());
    }

    private static InterviewCallEvent event(CallEventType type, Long user, int minute) {
        return InterviewCallEvent.builder().type(type).participantUserId(user).occurredAt(at(minute)).build();
    }

    private static VideoSdkSession.Participant participant(long user, VideoSdkSession.TimeLog... logs) {
        return new VideoSdkSession.Participant(String.valueOf(user), List.of(logs));
    }

    private static VideoSdkSession.TimeLog log(int start, int end) {
        return new VideoSdkSession.TimeLog(at(start), at(end));
    }

    private static Instant at(int minute) {
        return T0.plusSeconds(minute * 60L);
    }
}

package org.backend.interview.videosdk;

import org.backend.interview.entity.InterviewCallEvent;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tính thời gian có mặt của NTD / ứng viên và thời gian hai bên cùng có mặt từ các đoạn vào-ra phòng.
 */
public final class CallIntervals {

    public record Interval(Instant start, Instant end) {
    }

    public record Attendance(long employerSeconds, long candidateSeconds, long bothSeconds) {
    }

    private CallIntervals() {
    }

    public static Attendance of(List<Interval> employer, List<Interval> candidate) {
        List<Interval> mergedEmployer = merge(employer);
        List<Interval> mergedCandidate = merge(candidate);
        return new Attendance(seconds(mergedEmployer), seconds(mergedCandidate),
                overlapSeconds(mergedEmployer, mergedCandidate));
    }

    /**
     * Ghép JOINED → LEFT của từng người thành đoạn; SESSION_ENDED đóng mọi đoạn còn mở. Đoạn chưa đóng
     * (phiên chưa kết thúc) chưa được tính.
     */
    public static Attendance fromEvents(List<InterviewCallEvent> events, Long employerId, Long candidateId) {
        Map<Long, Instant> open = new HashMap<>();
        Map<Long, List<Interval>> intervals = new HashMap<>();
        List<InterviewCallEvent> sorted = events.stream()
                .sorted(Comparator.comparing(InterviewCallEvent::getOccurredAt)
                        .thenComparing(event -> event.getId() == null ? Long.MAX_VALUE : event.getId()))
                .toList();
        for (InterviewCallEvent event : sorted) {
            Long user = event.getParticipantUserId();
            switch (event.getType()) {
                case PARTICIPANT_JOINED -> open.putIfAbsent(user, event.getOccurredAt());
                case PARTICIPANT_LEFT -> {
                    Instant start = open.remove(user);
                    if (start != null) {
                        intervals.computeIfAbsent(user, key -> new ArrayList<>())
                                .add(new Interval(start, event.getOccurredAt()));
                    }
                }
                case SESSION_ENDED -> {
                    open.forEach((participant, start) -> intervals.computeIfAbsent(participant, key -> new ArrayList<>())
                            .add(new Interval(start, event.getOccurredAt())));
                    open.clear();
                }
                default -> {
                }
            }
        }
        return of(intervals.getOrDefault(employerId, List.of()), intervals.getOrDefault(candidateId, List.of()));
    }

    /**
     * Số liệu đối soát từ {@code GET /v2/sessions}: phiên / đoạn chưa kết thúc tính tới {@code now}.
     */
    public static SessionStats fromSessions(List<VideoSdkSession> sessions, Long employerId, Long candidateId,
                                            Instant now) {
        String employer = String.valueOf(employerId);
        String candidate = String.valueOf(candidateId);
        long duration = 0;
        Instant firstStart = null;
        Instant lastEnd = null;
        List<Interval> employerIntervals = new ArrayList<>();
        List<Interval> candidateIntervals = new ArrayList<>();
        for (VideoSdkSession session : sessions) {
            if (session.start() == null) continue;
            Instant end = session.end() == null ? now : session.end();
            if (end.isAfter(session.start())) duration += Duration.between(session.start(), end).toSeconds();
            if (firstStart == null || session.start().isBefore(firstStart)) firstStart = session.start();
            if (session.end() != null && (lastEnd == null || session.end().isAfter(lastEnd))) lastEnd = session.end();
            for (VideoSdkSession.Participant participant : session.participants()) {
                List<Interval> target = employer.equals(participant.participantId()) ? employerIntervals
                        : candidate.equals(participant.participantId()) ? candidateIntervals : null;
                if (target == null) continue;
                participant.timelog().forEach(log -> target.add(
                        new Interval(log.start(), log.end() == null ? end : log.end())));
            }
        }
        return new SessionStats(duration, of(employerIntervals, candidateIntervals), firstStart, lastEnd);
    }

    public record SessionStats(long durationSeconds, Attendance attendance, Instant firstStart, Instant lastEnd) {
    }

    static List<Interval> merge(List<Interval> intervals) {
        List<Interval> sorted = intervals.stream()
                .filter(interval -> interval.start() != null && interval.end() != null
                        && interval.end().isAfter(interval.start()))
                .sorted(Comparator.comparing(Interval::start))
                .toList();
        List<Interval> merged = new ArrayList<>();
        for (Interval interval : sorted) {
            Interval last = merged.isEmpty() ? null : merged.get(merged.size() - 1);
            if (last != null && !interval.start().isAfter(last.end())) {
                merged.set(merged.size() - 1, new Interval(last.start(),
                        interval.end().isAfter(last.end()) ? interval.end() : last.end()));
            } else {
                merged.add(interval);
            }
        }
        return merged;
    }

    static long seconds(List<Interval> merged) {
        return merged.stream().mapToLong(interval -> Duration.between(interval.start(), interval.end()).toSeconds()).sum();
    }

    static long overlapSeconds(List<Interval> first, List<Interval> second) {
        long total = 0;
        int i = 0;
        int j = 0;
        while (i < first.size() && j < second.size()) {
            Interval a = first.get(i);
            Interval b = second.get(j);
            Instant start = a.start().isAfter(b.start()) ? a.start() : b.start();
            Instant end = a.end().isBefore(b.end()) ? a.end() : b.end();
            if (end.isAfter(start)) total += Duration.between(start, end).toSeconds();
            if (a.end().isBefore(b.end())) i++;
            else j++;
        }
        return total;
    }
}

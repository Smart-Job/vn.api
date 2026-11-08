package org.backend.interview.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.RescheduleRequestResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.backend.interview.event.InterviewEvent;
import org.backend.interview.repository.InterviewRescheduleRequestRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Quy tắc dùng chung cho phía NTD và ứng viên.
 */
@Component
@RequiredArgsConstructor
public class InterviewSupport {
    private final InterviewProperties properties;
    private final InterviewRescheduleRequestRepository requestRepository;
    private final ApplicationEventPublisher eventPublisher;

    /** Bỏ phần lẻ dưới giây để so khớp giờ đề xuất gửi đi gửi lại giữa FE và DB. */
    public static Instant normalize(Instant time) {
        return time == null ? null : time.truncatedTo(ChronoUnit.SECONDS);
    }

    public static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** IR-04: cách hiện tại ít nhất min-lead-minutes và không quá max-schedule-days. */
    public void validateTime(Instant scheduledAt, Instant now) {
        if (scheduledAt.isBefore(now.plus(properties.getMinLeadMinutes(), ChronoUnit.MINUTES))
                || scheduledAt.isAfter(now.plus(properties.getMaxScheduleDays(), ChronoUnit.DAYS))) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_TIME_INVALID);
        }
    }

    public static BadRequestException invalidTransition() {
        return new BadRequestException(ErrorMessage.INTERVIEW_INVALID_STATUS_TRANSITION);
    }

    /** IR-13: buổi đã sát giờ thì coi như đã nhắc (email mời / dời lịch đã đủ). */
    public void resetReminder(Interview interview, Instant now) {
        boolean withinReminderWindow = !interview.getScheduledAt()
                .isAfter(now.plus(properties.getReminderMinutesBefore(), ChronoUnit.MINUTES));
        interview.setReminderSentAt(withinReminderWindow ? now : null);
    }

    /** IR-23: đổi giờ / thời lượng / hình thức thì bỏ phòng cũ, lần join sau tạo phòng mới. */
    public static List<String> detachRoom(Interview interview) {
        String roomId = interview.getVideosdkRoomId();
        interview.setVideosdkRoomId(null);
        interview.setRoomClosedAt(null);
        return roomId == null ? List.of() : List.of(roomId);
    }

    public static List<String> openRoom(Interview interview) {
        return interview.getVideosdkRoomId() != null && interview.getRoomClosedAt() == null
                ? List.of(interview.getVideosdkRoomId()) : List.of();
    }

    public Optional<InterviewRescheduleRequest> pending(Interview interview) {
        return requestRepository.findFirstByInterview_IdAndStatus(interview.getId(), RescheduleRequestStatus.PENDING);
    }

    /** IR-31, IR-82, IR-83: buổi bị dời / hủy / từ chối tham gia thì đóng đề xuất đang chờ. */
    public void closePending(Interview interview) {
        pending(interview).ifPresent(request -> {
            request.setStatus(RescheduleRequestStatus.CLOSED);
            requestRepository.save(request);
        });
    }

    public void publish(Interview interview, InterviewAction action, List<String> roomIdsToClose) {
        eventPublisher.publishEvent(new InterviewEvent(interview.getId(), action, roomIdsToClose));
    }

    public boolean needsAction(Interview interview, Instant now) {
        return interview.getStatus() == InterviewStatus.RESCHEDULE_REQUESTED
                || interview.getStatus().isOpen() && interview.getEndsAt().isBefore(now);
    }

    public boolean candidateNeedsAction(Interview interview, Instant now, boolean hasPendingReschedule) {
        return interview.getStatus() == InterviewStatus.SCHEDULED
                && interview.getConfirmedAt() == null
                && interview.getEndsAt().isAfter(now)
                && !hasPendingReschedule;
    }

    public int rescheduleRequestsLeft(long used) {
        return (int) Math.max(0, properties.getMaxRescheduleRequests() - used);
    }

    public InterviewResponse response(Interview interview, Instant now) {
        return InterviewResponse.from(interview, properties, now);
    }

    /** Danh sách: gom đề xuất đang chờ và số lượt đã dùng bằng 2 query cho cả trang. */
    public List<InterviewResponse> responses(List<Interview> interviews, Instant now, boolean employerView) {
        if (interviews.isEmpty()) return List.of();
        List<Long> ids = interviews.stream().map(Interview::getId).toList();
        Map<Long, InterviewRescheduleRequest> pending = requestRepository
                .findByInterview_IdInAndStatus(ids, RescheduleRequestStatus.PENDING).stream()
                .collect(Collectors.toMap(request -> request.getInterview().getId(), Function.identity()));
        Map<Long, Long> used = employerView ? Map.of() : requestRepository.countByInterviewIds(ids).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return interviews.stream().map(interview -> {
            InterviewResponse.InterviewResponseBuilder builder = response(interview, now).toBuilder()
                    .pendingRescheduleRequest(RescheduleRequestResponse.from(pending.get(interview.getId())));
            if (employerView) builder.needsAction(needsAction(interview, now));
            else builder.needsAction(candidateNeedsAction(interview, now, pending.containsKey(interview.getId())))
                    .rescheduleRequestsLeft(rescheduleRequestsLeft(used.getOrDefault(interview.getId(), 0L)));
            return builder.build();
        }).toList();
    }
}

package org.backend.interview.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.entity.Application;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.dto.response.InterviewConflictResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.ConflictSide;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.service.InterviewConflictService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class InterviewConflictServiceImpl implements InterviewConflictService {
    /** JPQL "i.id <> null" luôn sai nên dùng id không tồn tại khi không loại trừ buổi nào. */
    private static final long NO_INTERVIEW = 0L;

    private final InterviewRepository interviewRepository;

    @Override
    @Transactional(readOnly = true)
    public List<InterviewConflictResponse> find(Long employerId, Long candidateId, Instant start, Instant end,
                                                Long excludeInterviewId) {
        return interviewRepository.findOverlapping(InterviewStatus.OPEN, employerId, candidateId, start, end,
                        excludeInterviewId == null ? NO_INTERVIEW : excludeInterviewId).stream()
                .map(interview -> toResponse(interview, employerId))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public void check(Long employerId, Long candidateId, Collection<Instant> starts, int durationMinutes,
                      Long excludeInterviewId, boolean confirmConflict) {
        if (confirmConflict) return;
        Map<String, InterviewConflictResponse> conflicts = new LinkedHashMap<>();
        for (Instant start : starts) {
            find(employerId, candidateId, start, start.plus(durationMinutes, ChronoUnit.MINUTES), excludeInterviewId)
                    .forEach(conflict -> conflicts.putIfAbsent(conflict.getInterviewId() != null
                            ? "#" + conflict.getInterviewId()
                            : conflict.getStartAt() + "/" + conflict.getEndAt(), conflict));
        }
        if (!conflicts.isEmpty()) {
            throw new ConflictException(ErrorMessage.INTERVIEW_SCHEDULE_CONFLICT)
                    .withData(Map.of("conflicts", List.copyOf(conflicts.values())));
        }
    }

    private InterviewConflictResponse toResponse(Interview interview, Long employerId) {
        Application application = interview.getApplication();
        InterviewConflictResponse.InterviewConflictResponseBuilder builder = InterviewConflictResponse.builder()
                .type(interview.getType()).status(interview.getStatus())
                .startAt(interview.getScheduledAt()).endAt(interview.getEndsAt());
        if (employerId == null) {
            return builder.side(ConflictSide.CANDIDATE)
                    .interviewId(interview.getId()).roundNo(interview.getRoundNo())
                    .postTitle(application.getPost().getTitle())
                    .companyName(application.getPost().getCompany().getName())
                    .build();
        }
        if (Objects.equals(interview.getEmployer().getId(), employerId)) {
            return builder.side(ConflictSide.EMPLOYER)
                    .interviewId(interview.getId()).roundNo(interview.getRoundNo())
                    .candidateName(application.getFullName())
                    .postTitle(application.getPost().getTitle())
                    .build();
        }
        return builder.side(ConflictSide.CANDIDATE).build();
    }
}

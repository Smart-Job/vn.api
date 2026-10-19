package org.backend.interview.service;

import org.backend.interview.dto.response.InterviewConflictResponse;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface InterviewConflictService {

    /**
     * Buổi đang mở giao khung [start, end). {@code employerId} khác null: góc nhìn NTD (buổi của NTD + buổi của
     * ứng viên); null: góc nhìn ứng viên (chỉ buổi của ứng viên).
     */
    List<InterviewConflictResponse> find(Long employerId, Long candidateId, Instant start, Instant end,
                                         Long excludeInterviewId);

    /**
     * Ném 409 {@code INTERVIEW_SCHEDULE_CONFLICT} kèm {@code data.conflicts} nếu có buổi trùng với một trong các
     * giờ bắt đầu, trừ khi {@code confirmConflict}.
     */
    void check(Long employerId, Long candidateId, Collection<Instant> starts, int durationMinutes,
               Long excludeInterviewId, boolean confirmConflict);
}

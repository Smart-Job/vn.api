package org.backend.interview.service;

import org.backend.common.response.PageResponse;
import org.backend.interview.dto.request.DeclineInterviewRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleRequestCreateRequest;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.JoinInterviewResponse;

/**
 * Phỏng vấn phía ứng viên.
 */
public interface InterviewService {
    PageResponse<InterviewResponse> search(InterviewFilterRequest request);
    InterviewResponse get(Long id);
    InterviewResponse confirm(Long id);
    InterviewResponse decline(Long id, DeclineInterviewRequest request);
    InterviewResponse requestReschedule(Long id, RescheduleRequestCreateRequest request);
    InterviewResponse withdrawReschedule(Long id);
    JoinInterviewResponse join(Long id);
}

package org.backend.interview.service;

import org.backend.common.response.PageResponse;
import org.backend.interview.dto.request.CancelInterviewRequest;
import org.backend.interview.dto.request.InterviewRequest;
import org.backend.interview.dto.request.InterviewFeedbackRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleAcceptRequest;
import org.backend.interview.dto.request.RescheduleRejectRequest;
import org.backend.interview.dto.response.InterviewFeedbackResponse;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.JoinInterviewResponse;

public interface EmployerInterviewService {
    InterviewResponse create(Long applicationId, InterviewRequest request);
    PageResponse<InterviewResponse> search(InterviewFilterRequest request);
    InterviewResponse get(Long id);
    InterviewResponse update(Long id, InterviewRequest request);
    InterviewResponse cancel(Long id, CancelInterviewRequest request);
    InterviewResponse acceptReschedule(Long id, RescheduleAcceptRequest request);
    InterviewResponse rejectReschedule(Long id, RescheduleRejectRequest request);
    InterviewResponse complete(Long id);
    InterviewResponse noShow(Long id);
    InterviewFeedbackResponse saveFeedback(Long id, InterviewFeedbackRequest request);
    JoinInterviewResponse join(Long id);
}

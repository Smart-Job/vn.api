package org.backend.interview.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.application.enums.ApplicationActorType;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.dto.request.DeclineInterviewRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleRequestCreateRequest;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.JoinInterviewResponse;
import org.backend.interview.dto.response.RescheduleRequestResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.repository.InterviewRescheduleRequestRepository;
import org.backend.interview.service.InterviewCallService;
import org.backend.payment.service.CallMinuteBillingService;
import org.backend.interview.service.InterviewConflictService;
import org.backend.interview.service.InterviewService;
import org.backend.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class InterviewServiceImpl implements InterviewService {
    private final InterviewRepository interviewRepository;
    private final InterviewRescheduleRequestRepository requestRepository;
    private final InterviewConflictService conflictService;
    private final InterviewCallService callService;
    private final InterviewSupport support;
    private final InterviewProperties properties;
    private final UserService userService;
    private final CallMinuteBillingService callMinuteBillingService;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InterviewResponse> search(InterviewFilterRequest request) {
        InterviewFilterRequest filter = request == null ? new InterviewFilterRequest() : request;
        filter.setCandidateId(userService.getCurrentUserLogin().getId());
        filter.setEmployerId(null);
        Instant now = Instant.now();
        filter.setNow(now);
        Page<Interview> page = interviewRepository.findAll(filter.toSpecification(), filter.toPageable());
        return PageResponse.from(new PageImpl<>(support.responses(page.getContent(), now, false),
                page.getPageable(), page.getTotalElements()));
    }

    @Override
    @Transactional(readOnly = true)
    public InterviewResponse get(Long id) {
        return detail(owned(id));
    }

    @Override
    @Transactional
    public InterviewResponse confirm(Long id) {
        Interview interview = owned(id);
        Instant now = Instant.now();
        if (interview.getStatus() != InterviewStatus.SCHEDULED || !now.isBefore(interview.getEndsAt())) {
            throw InterviewSupport.invalidTransition();
        }
        interview.setStatus(InterviewStatus.CONFIRMED);
        interview.setConfirmedAt(now);
        interview = interviewRepository.saveAndFlush(interview);
        support.publish(interview, InterviewAction.CONFIRMED, List.of());
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse decline(Long id, DeclineInterviewRequest request) {
        Interview interview = owned(id);
        if (!interview.getStatus().canTransitionTo(InterviewStatus.DECLINED)
                || !Instant.now().isBefore(interview.getEndsAt())) {
            throw InterviewSupport.invalidTransition();
        }
        InterviewRescheduleRequest pending = support.pending(interview).orElse(null);
        boolean confirmedBefore = interview.getStatus() == InterviewStatus.CONFIRMED
                || pending != null && pending.getFromStatus() == InterviewStatus.CONFIRMED;
        if (pending != null) {
            pending.setStatus(RescheduleRequestStatus.CLOSED);
            requestRepository.save(pending);
        }
        interview.setStatus(InterviewStatus.DECLINED);
        interview.setDeclineReason(request.getReason().trim());
        interview.setDeclinedAfterConfirm(confirmedBefore);
        List<String> rooms = InterviewSupport.openRoom(interview);
        interview = interviewRepository.saveAndFlush(interview);
        callMinuteBillingService.markEnded(interview.getId());
        support.publish(interview, InterviewAction.DECLINED, rooms);
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse requestReschedule(Long id, RescheduleRequestCreateRequest request) {
        Interview interview = owned(id);
        Instant now = Instant.now();
        if (!interview.getStatus().canJoin() || !now.isBefore(interview.getScheduledAt())) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_RESCHEDULE_NOT_ALLOWED);
        }
        // IR-71: 1–3 giờ, không trùng nhau, không trùng giờ hiện tại, mỗi giờ thỏa IR-04.
        Set<Instant> times = new LinkedHashSet<>();
        for (Instant time : request.getProposedTimes()) {
            Instant normalized = InterviewSupport.normalize(time);
            if (!times.add(normalized) || normalized.equals(interview.getScheduledAt())) {
                throw new BadRequestException(ErrorMessage.INTERVIEW_TIME_INVALID);
            }
            support.validateTime(normalized, now);
        }
        if (requestRepository.countByInterview_Id(interview.getId()) >= properties.getMaxRescheduleRequests()) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_RESCHEDULE_LIMIT_REACHED);
        }
        if (support.pending(interview).isPresent()) throw new ConflictException(ErrorMessage.INTERVIEW_RESCHEDULE_PENDING);
        conflictService.check(null, interview.getCandidate().getId(), times, interview.getDurationMinutes(),
                interview.getId(), request.isConfirmConflict());
        requestRepository.saveAndFlush(InterviewRescheduleRequest.builder()
                .interview(interview).proposedTimes(new ArrayList<>(times)).reason(request.getReason().trim())
                .fromStatus(interview.getStatus()).originalScheduledAt(interview.getScheduledAt())
                .status(RescheduleRequestStatus.PENDING).build());
        interview.setStatus(InterviewStatus.RESCHEDULE_REQUESTED);
        interview = interviewRepository.saveAndFlush(interview);
        support.publish(interview, InterviewAction.RESCHEDULE_REQUESTED, List.of());
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse withdrawReschedule(Long id) {
        Interview interview = owned(id);
        InterviewRescheduleRequest pending = interview.getStatus() == InterviewStatus.RESCHEDULE_REQUESTED
                ? support.pending(interview).orElse(null) : null;
        if (pending == null) throw new BadRequestException(ErrorMessage.INTERVIEW_RESCHEDULE_NOT_PENDING);
        // IR-77: về trạng thái trước khi đề xuất; không gửi email, lượt đề xuất vẫn bị tính.
        pending.setStatus(RescheduleRequestStatus.WITHDRAWN);
        requestRepository.save(pending);
        interview.setStatus(pending.getFromStatus());
        interview = interviewRepository.saveAndFlush(interview);
        return detail(interview);
    }

    @Override
    public JoinInterviewResponse join(Long id) {
        return callService.join(id, ApplicationActorType.CANDIDATE);
    }

    private InterviewResponse detail(Interview interview) {
        Instant now = Instant.now();
        InterviewRescheduleRequest pending = support.pending(interview).orElse(null);
        return support.response(interview, now).toBuilder()
                .pendingRescheduleRequest(RescheduleRequestResponse.from(pending))
                .needsAction(support.candidateNeedsAction(interview, now, pending != null))
                .rescheduleRequestsLeft(support.rescheduleRequestsLeft(requestRepository.countByInterview_Id(interview.getId())))
                .build();
    }

    private Interview owned(Long id) {
        return interviewRepository.findByIdAndCandidate_Id(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.INTERVIEW_NOT_FOUND));
    }
}

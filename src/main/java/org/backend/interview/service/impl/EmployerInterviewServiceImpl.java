package org.backend.interview.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.service.AddressService;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.service.ApplicationStatusService;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.common.response.PageResponse;
import org.backend.interview.config.VideoSdkProperties;
import org.backend.interview.dto.request.CancelInterviewRequest;
import org.backend.interview.dto.request.InterviewRequest;
import org.backend.interview.dto.request.InterviewFeedbackRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleAcceptRequest;
import org.backend.interview.dto.request.RescheduleRejectRequest;
import org.backend.interview.dto.response.CallEventResponse;
import org.backend.interview.dto.response.InterviewFeedbackResponse;
import org.backend.interview.dto.response.InterviewResponse;
import org.backend.interview.dto.response.JoinInterviewResponse;
import org.backend.interview.dto.response.RescheduleRequestResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewFeedback;
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.FeedbackNextStep;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.backend.interview.repository.InterviewCallEventRepository;
import org.backend.interview.repository.InterviewFeedbackRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.repository.InterviewRescheduleRequestRepository;
import org.backend.interview.service.EmployerInterviewService;
import org.backend.interview.service.InterviewCallService;
import org.backend.payment.service.CallMinuteBillingService;
import org.backend.interview.service.InterviewConflictService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EmployerInterviewServiceImpl implements EmployerInterviewService {
    private static final Set<ApplicationStatus> ELIGIBLE_APPLICATION_STATUSES =
            EnumSet.of(ApplicationStatus.APPLIED, ApplicationStatus.REVIEWING, ApplicationStatus.INTERVIEW);
    private static final String FAILED_INTERVIEW_REASON = "FAILED_INTERVIEW";

    private final InterviewRepository interviewRepository;
    private final InterviewFeedbackRepository feedbackRepository;
    private final InterviewRescheduleRequestRepository requestRepository;
    private final InterviewCallEventRepository eventRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusService applicationStatusService;
    private final InterviewConflictService conflictService;
    private final InterviewCallService callService;
    private final InterviewSupport support;
    private final AddressService addressService;
    private final VideoSdkProperties videoSdkProperties;
    private final UserService userService;
    private final CallMinuteBillingService callMinuteBillingService;

    @Override
    @Transactional
    public InterviewResponse create(Long applicationId, InterviewRequest request) {
        User employer = userService.getCurrentUserLogin();
        Application application = applicationRepository.findByIdAndPost_Employer_Id(applicationId, employer.getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.APPLICATION_NOT_FOUND));
        if (!ELIGIBLE_APPLICATION_STATUSES.contains(application.getStatus())) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_APPLICATION_NOT_ELIGIBLE);
        }
        if (interviewRepository.existsOpenByApplicationId(applicationId)) {
            throw new ConflictException(ErrorMessage.INTERVIEW_ALREADY_OPEN);
        }
        requireNextRoundDecided(applicationId);
        Instant now = Instant.now();
        Instant scheduledAt = InterviewSupport.normalize(request.getScheduledAt());
        support.validateTime(scheduledAt, now);
        validateFormat(request.getType(), request.getAddress(), true);
        conflictService.check(employer.getId(), application.getCandidate().getId(), List.of(scheduledAt),
                request.getDurationMinutes(), null, request.isConfirmConflict());

        // IR-10: buổi không diễn ra không làm tăng số vòng.
        int roundNo = (int) interviewRepository.countByApplication_IdAndStatus(applicationId, InterviewStatus.COMPLETED) + 1;
        Interview interview = Interview.builder()
                .application(application).employer(employer).candidate(application.getCandidate())
                .roundNo(roundNo).status(InterviewStatus.SCHEDULED).build();
        applyFields(interview, request, scheduledAt);
        support.resetReminder(interview, now);
        interview = interviewRepository.saveAndFlush(interview);
        // Buổi ONLINE giữ phút gọi ngay khi đặt lịch; thiếu phút thì rollback, không tạo buổi.
        callMinuteBillingService.syncReservation(interview);
        // IR-11: đường duy nhất vào INTERVIEW; không phát ApplicationEvent để ứng viên chỉ nhận email mời.
        if (application.getStatus() != ApplicationStatus.INTERVIEW) {
            applicationStatusService.change(application, ApplicationStatus.INTERVIEW, ApplicationActorType.EMPLOYER,
                    employer, null, null, false, false);
        }
        support.publish(interview, InterviewAction.INVITED, List.of());
        return detail(interview);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<InterviewResponse> search(InterviewFilterRequest request) {
        InterviewFilterRequest filter = request == null ? new InterviewFilterRequest() : request;
        filter.setEmployerId(userService.getCurrentUserLogin().getId());
        filter.setCandidateId(null);
        Instant now = Instant.now();
        filter.setNow(now);
        Page<Interview> page = interviewRepository.findAll(filter.toSpecification(), filter.toPageable());
        return PageResponse.from(new PageImpl<>(support.responses(page.getContent(), now, true),
                page.getPageable(), page.getTotalElements()));
    }

    @Override
    @Transactional(readOnly = true)
    public InterviewResponse get(Long id) {
        return detail(owned(id));
    }

    @Override
    @Transactional
    public InterviewResponse update(Long id, InterviewRequest request) {
        Interview interview = owned(id);
        if (!interview.getStatus().isOpen()) throw InterviewSupport.invalidTransition();
        Instant now = Instant.now();
        Instant scheduledAt = InterviewSupport.normalize(request.getScheduledAt());
        boolean timeChanged = !scheduledAt.equals(interview.getScheduledAt())
                || !request.getDurationMinutes().equals(interview.getDurationMinutes());
        boolean rescheduled = timeChanged || request.getType() != interview.getType();
        if (!scheduledAt.equals(interview.getScheduledAt())) support.validateTime(scheduledAt, now);
        validateFormat(request.getType(), request.getAddress(), request.getType() != interview.getType());
        if (timeChanged) {
            conflictService.check(interview.getEmployer().getId(), interview.getCandidate().getId(),
                    List.of(scheduledAt), request.getDurationMinutes(), interview.getId(), request.isConfirmConflict());
        }
        boolean detailsChanged = !Objects.equals(InterviewSupport.trim(request.getRoundTitle()), interview.getRoundTitle())
                || !Objects.equals(InterviewSupport.trim(request.getContactInfo()), interview.getContactInfo())
                || !Objects.equals(InterviewSupport.trim(request.getNoteForCandidate()), interview.getNoteForCandidate())
                || request.getType() == InterviewType.ONSITE && !sameAddress(request.getAddress(), interview.getAddress());
        List<String> roomsToClose = List.of();
        if (rescheduled) {
            // IR-22, IR-82: về SCHEDULED, ứng viên xác nhận lại; đề xuất đang chờ (nếu có) bị đóng.
            if (interview.getStatus() == InterviewStatus.RESCHEDULE_REQUESTED) support.closePending(interview);
            interview.setStatus(InterviewStatus.SCHEDULED);
            interview.setConfirmedAt(null);
            roomsToClose = InterviewSupport.detachRoom(interview);
        }
        applyFields(interview, request, scheduledAt);
        if (rescheduled) support.resetReminder(interview, now);
        interview = interviewRepository.saveAndFlush(interview);
        callMinuteBillingService.syncReservation(interview);
        if (rescheduled || detailsChanged) {
            support.publish(interview, rescheduled ? InterviewAction.RESCHEDULED : InterviewAction.UPDATED, roomsToClose);
        }
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse cancel(Long id, CancelInterviewRequest request) {
        Interview interview = owned(id);
        if (!interview.getStatus().canTransitionTo(InterviewStatus.CANCELLED)) throw InterviewSupport.invalidTransition();
        support.closePending(interview);
        interview.setStatus(InterviewStatus.CANCELLED);
        interview.setCancelledBy(ApplicationActorType.EMPLOYER);
        interview.setCancelReason(request.getReason().trim());
        List<String> rooms = InterviewSupport.openRoom(interview);
        interview = interviewRepository.saveAndFlush(interview);
        Application application = interview.getApplication();
        if (application.getStatus() == ApplicationStatus.INTERVIEW
                && !interviewRepository.existsOpenByApplicationId(application.getId())
                && interviewRepository.countByApplication_IdAndStatus(
                        application.getId(), InterviewStatus.COMPLETED) == 0) {
            applicationStatusService.change(application, ApplicationStatus.REVIEWING,
                    ApplicationActorType.EMPLOYER, interview.getEmployer(), null, null, false, false);
        }
        callMinuteBillingService.markEnded(interview.getId());
        support.publish(interview, InterviewAction.CANCELLED, rooms);
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse acceptReschedule(Long id, RescheduleAcceptRequest request) {
        User employer = userService.getCurrentUserLogin();
        Interview interview = owned(id);
        InterviewRescheduleRequest pending = pendingRequest(interview);
        Instant now = Instant.now();
        Instant selected = InterviewSupport.normalize(request.getSelectedTime());
        if (pending.getProposedTimes().stream().map(InterviewSupport::normalize).noneMatch(selected::equals)) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_TIME_INVALID);
        }
        support.validateTime(selected, now);
        conflictService.check(interview.getEmployer().getId(), null, List.of(selected),
                interview.getDurationMinutes(), interview.getId(), request.isConfirmConflict());
        // IR-80: giờ do ứng viên đề xuất nên coi như ứng viên đã xác nhận.
        interview.setScheduledAt(selected);
        interview.setStatus(InterviewStatus.CONFIRMED);
        interview.setConfirmedAt(now);
        List<String> rooms = InterviewSupport.detachRoom(interview);
        support.resetReminder(interview, now);
        pending.setStatus(RescheduleRequestStatus.ACCEPTED);
        pending.setSelectedTime(selected);
        pending.setRespondedBy(employer);
        pending.setRespondedAt(now);
        requestRepository.save(pending);
        interview = interviewRepository.saveAndFlush(interview);
        callMinuteBillingService.syncReservation(interview);
        support.publish(interview, InterviewAction.RESCHEDULE_ACCEPTED, rooms);
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse rejectReschedule(Long id, RescheduleRejectRequest request) {
        User employer = userService.getCurrentUserLogin();
        Interview interview = owned(id);
        InterviewRescheduleRequest pending = pendingRequest(interview);
        Instant now = Instant.now();
        // IR-81: giữ giờ cũ nên giờ cũ phải còn ở tương lai; không thì NTD dời lịch hoặc hủy.
        if (!now.isBefore(interview.getScheduledAt())) throw new BadRequestException(ErrorMessage.INTERVIEW_TIME_INVALID);
        interview.setStatus(InterviewStatus.SCHEDULED);
        interview.setConfirmedAt(null);
        pending.setStatus(RescheduleRequestStatus.REJECTED);
        pending.setResponseNote(InterviewSupport.trim(request.getNote()));
        pending.setRespondedBy(employer);
        pending.setRespondedAt(now);
        requestRepository.save(pending);
        interview = interviewRepository.saveAndFlush(interview);
        support.publish(interview, InterviewAction.RESCHEDULE_REJECTED, List.of());
        return detail(interview);
    }

    @Override
    @Transactional
    public InterviewResponse complete(Long id) {
        return end(id, InterviewStatus.COMPLETED);
    }

    @Override
    @Transactional
    public InterviewResponse noShow(Long id) {
        return end(id, InterviewStatus.NO_SHOW);
    }

    @Override
    @Transactional
    public InterviewFeedbackResponse saveFeedback(Long id, InterviewFeedbackRequest request) {
        User employer = userService.getCurrentUserLogin();
        Interview interview = owned(id);
        if (interview.getStatus() != InterviewStatus.COMPLETED) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_FEEDBACK_NOT_ALLOWED);
        }
        if (!request.getNextStep().allows(request.getResult())) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_FEEDBACK_NEXT_STEP_INVALID);
        }
        Application application = interview.getApplication();
        boolean latest = !interviewRepository.existsByApplication_IdAndIdGreaterThan(application.getId(), interview.getId());
        InterviewFeedback feedback = feedbackRepository.findByInterview_Id(id).orElse(null);
        // IR-58: điểm và nhận xét luôn sửa được; result / nextStep khóa khi đã áp vào đơn hoặc đã có buổi sau.
        if (feedback != null && (feedback.getResult() != request.getResult() || feedback.getNextStep() != request.getNextStep())
                && (feedback.getAppliedToApplicationAt() != null || !latest)) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_FEEDBACK_RESULT_LOCKED);
        }
        if (feedback == null) feedback = InterviewFeedback.builder().interview(interview).author(employer).build();
        feedback.setTechnicalScore(request.getTechnicalScore());
        feedback.setCommunicationScore(request.getCommunicationScore());
        feedback.setEnglishScore(request.getEnglishScore());
        feedback.setComment(InterviewSupport.trim(request.getComment()));
        feedback.setResult(request.getResult());
        feedback.setNextStep(request.getNextStep());
        feedback.setShareResultWithCandidate(request.isShareResultWithCandidate());

        // IR-55, IR-57: chỉ đánh giá của buổi mới nhất, chưa áp, khi đơn còn ở INTERVIEW mới đổi trạng thái đơn.
        boolean applicationUpdated = false;
        if (feedback.getAppliedToApplicationAt() == null && request.getNextStep().changesApplication() && latest
                && application.getStatus() == ApplicationStatus.INTERVIEW) {
            feedback = feedbackRepository.saveAndFlush(feedback);
            if (request.getNextStep() == FeedbackNextStep.OFFER) {
                applicationStatusService.change(application, ApplicationStatus.OFFER, ApplicationActorType.EMPLOYER,
                        employer, null, null, false, true);
            } else {
                applicationStatusService.change(application, ApplicationStatus.REJECTED, ApplicationActorType.EMPLOYER,
                        employer, FAILED_INTERVIEW_REASON, null, request.isShareResultWithCandidate(), true);
            }
            feedback.setAppliedToApplicationAt(Instant.now());
            applicationUpdated = true;
        }
        feedback = feedbackRepository.saveAndFlush(feedback);
        return InterviewFeedbackResponse.from(feedback).toBuilder()
                .applicationUpdated(applicationUpdated)
                .applicationStatus(application.getStatus())
                .nextRoundNo(request.getNextStep() == FeedbackNextStep.NEXT_ROUND ? interview.getRoundNo() + 1 : null)
                .build();
    }

    @Override
    public JoinInterviewResponse join(Long id) {
        return callService.join(id, ApplicationActorType.EMPLOYER);
    }

    private InterviewResponse end(Long id, InterviewStatus target) {
        Interview interview = owned(id);
        if (!interview.getStatus().canJoin()) throw InterviewSupport.invalidTransition();
        Instant now = Instant.now();
        if (now.isBefore(interview.getScheduledAt())) throw new BadRequestException(ErrorMessage.INTERVIEW_NOT_STARTED);
        interview.setStatus(target);
        interview.setEndedAt(now);
        List<String> rooms = InterviewSupport.openRoom(interview);
        interview = interviewRepository.saveAndFlush(interview);
        callMinuteBillingService.markEnded(interview.getId());
        support.publish(interview, InterviewAction.ENDED, rooms);
        return detail(interview);
    }

    /** IR-06, IR-07. */
    /**
     * IR-14: buổi mới nhất đã COMPLETED thì phải có đánh giá NEXT_ROUND mới tạo được vòng sau. Buổi không diễn ra
     * (DECLINED / CANCELLED / NO_SHOW) thì hẹn lại cùng vòng, không cần đánh giá.
     */
    private void requireNextRoundDecided(Long applicationId) {
        Interview latest = interviewRepository.findFirstByApplication_IdOrderByCreatedAtDescIdDesc(applicationId).orElse(null);
        if (latest == null || latest.getStatus() != InterviewStatus.COMPLETED) return;
        boolean nextRound = feedbackRepository.findByInterview_Id(latest.getId())
                .map(feedback -> feedback.getNextStep() == FeedbackNextStep.NEXT_ROUND)
                .orElse(false);
        if (!nextRound) throw new BadRequestException(ErrorMessage.INTERVIEW_NEXT_ROUND_NOT_DECIDED);
    }

    private void validateFormat(InterviewType type, AddressRequest address, boolean checkVideo) {
        if (type == InterviewType.ONSITE && address == null) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_LOCATION_REQUIRED);
        }
        if (type == InterviewType.ONLINE && checkVideo && !videoSdkProperties.isConfigured()) {
            throw new ServiceUnavailableException(ErrorMessage.INTERVIEW_VIDEO_UNAVAILABLE);
        }
    }

    private void applyFields(Interview interview, InterviewRequest request, Instant scheduledAt) {
        interview.setType(request.getType());
        interview.setScheduledAt(scheduledAt);
        interview.setDurationMinutes(request.getDurationMinutes());
        interview.setRoundTitle(InterviewSupport.trim(request.getRoundTitle()));
        interview.setAddress(request.getType() == InterviewType.ONSITE
                ? addressService.save(request.getAddress(), interview.getAddress()) : null);
        interview.setContactInfo(InterviewSupport.trim(request.getContactInfo()));
        interview.setNoteForCandidate(InterviewSupport.trim(request.getNoteForCandidate()));
    }

    private static boolean sameAddress(AddressRequest request, Address address) {
        if (request == null || address == null) return request == null && address == null;
        return Objects.equals(request.getProvinceCode(), address.getProvince() == null ? null : address.getProvince().getCode())
                && Objects.equals(request.getWardCode(), address.getWard() == null ? null : address.getWard().getCode())
                && Objects.equals(InterviewSupport.trim(request.getDetailAddress()), address.getDetailAddress());
    }

    private InterviewRescheduleRequest pendingRequest(Interview interview) {
        if (interview.getStatus() != InterviewStatus.RESCHEDULE_REQUESTED) {
            throw new BadRequestException(ErrorMessage.INTERVIEW_RESCHEDULE_NOT_PENDING);
        }
        return support.pending(interview)
                .orElseThrow(() -> new BadRequestException(ErrorMessage.INTERVIEW_RESCHEDULE_NOT_PENDING));
    }

    private InterviewResponse detail(Interview interview) {
        Instant now = Instant.now();
        List<RescheduleRequestResponse> requests = requestRepository
                .findByInterview_IdOrderByCreatedAtAscIdAsc(interview.getId()).stream()
                .map(RescheduleRequestResponse::from).toList();
        return support.response(interview, now).toBuilder()
                .needsAction(support.needsAction(interview, now))
                .pendingRescheduleRequest(requests.stream()
                        .filter(request -> request.getStatus() == RescheduleRequestStatus.PENDING).findFirst().orElse(null))
                .rescheduleRequests(requests)
                .employerJoinedAt(interview.getEmployerJoinedAt())
                .candidateJoinedAt(interview.getCandidateJoinedAt())
                .callStartedAt(interview.getCallStartedAt())
                .callEndedAt(interview.getCallEndedAt())
                .callDurationSeconds(interview.getCallDurationSeconds())
                .employerAttendedSeconds(interview.getEmployerAttendedSeconds())
                .candidateAttendedSeconds(interview.getCandidateAttendedSeconds())
                .bothAttendedSeconds(interview.getBothAttendedSeconds())
                .callSyncedAt(interview.getCallSyncedAt())
                .callEvents(eventRepository.findByInterviewIdOrderByOccurredAtAscIdAsc(interview.getId()).stream()
                        .map(event -> CallEventResponse.from(event, interview)).toList())
                .feedback(feedbackRepository.findByInterview_Id(interview.getId())
                        .map(InterviewFeedbackResponse::from).orElse(null))
                .build();
    }

    private Interview owned(Long id) {
        return interviewRepository.findByIdAndEmployer_Id(id, userService.getCurrentUserLogin().getId())
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.INTERVIEW_NOT_FOUND));
    }
}

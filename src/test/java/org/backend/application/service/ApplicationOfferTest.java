package org.backend.application.service;

import org.backend.application.config.ApplicationProperties;
import org.backend.application.dto.request.RespondOfferRequest;
import org.backend.application.dto.request.SendOfferRequest;
import org.backend.application.dto.request.UpdateApplicationStatusRequest;
import org.backend.application.dto.request.WithdrawApplicationRequest;
import org.backend.application.entity.Application;
import org.backend.application.entity.ApplicationOffer;
import org.backend.application.enums.ApplicationHistoryAction;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.OfferStatus;
import org.backend.application.event.ApplicationEvent;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.impl.ApplicationServiceImpl;
import org.backend.application.service.impl.ApplicationStatusServiceImpl;
import org.backend.application.service.impl.EmployerApplicationServiceImpl;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewFeedback;
import org.backend.interview.enums.InterviewResult;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.repository.InterviewFeedbackRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.RecruitmentRound;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.repository.RecruitmentRoundRepository;
import org.backend.post.service.PostPublicationPolicy;
import org.backend.resume.repository.ResumeRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Luồng 8 (đặc tả 9.4 – 9.5): điều kiện sang OFFER, NTD gửi đề nghị, ứng viên chấp nhận / từ chối. */
class ApplicationOfferTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final ApplicationStatusHistoryRepository histories = mock(ApplicationStatusHistoryRepository.class);
    private final InterviewRepository interviews = mock(InterviewRepository.class);
    private final InterviewFeedbackRepository feedbacks = mock(InterviewFeedbackRepository.class);
    private final ApplicationOfferRepository offers = mock(ApplicationOfferRepository.class);
    private final LookupValueRepository lookups = mock(LookupValueRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final UserService users = mock(UserService.class);
    private final PostPublicationPolicy publication = mock(PostPublicationPolicy.class);
    private final EmployerPostRepository posts = mock(EmployerPostRepository.class);
    private final RecruitmentRoundRepository rounds = mock(RecruitmentRoundRepository.class);

    private final ApplicationStatusService statusService = new ApplicationStatusServiceImpl(applications, histories,
            lookups, interviews, events, feedbacks, offers);
    private final EmployerApplicationServiceImpl employerService = new EmployerApplicationServiceImpl(applications,
            histories, mock(ApplicationNoteRepository.class), statusService, interviews, mock(ResumeService.class),
            users, events, offers, mock(org.backend.application.repository.ApplicationAiAssessmentRepository.class));
    private final ApplicationServiceImpl candidateService = new ApplicationServiceImpl(publication,
            applications, histories, posts, mock(ResumeRepository.class),
            mock(ResumeService.class), users, new ApplicationProperties(), events, statusService, offers, rounds,
            mock(org.backend.application.repository.ApplicationAiAssessmentRepository.class));

    private final User employer = User.builder().id(4L).build();
    private final User candidate = User.builder().id(7L).build();
    private final Application application = Application.builder().id(9L).candidate(candidate)
            .post(EmployerPost.builder().id(1L).status(org.backend.post.enums.PostStatus.ACTIVE)
                    .recruitmentRound(1).positions(1).build()).recruitmentRound(1)
            .status(ApplicationStatus.INTERVIEW)
            .statusChangedAt(Instant.now()).version(2L).build();

    @BeforeEach
    void setUp() {
        when(applications.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(offers.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(applications.findByIdAndPost_Employer_Id(9L, 4L)).thenReturn(Optional.of(application));
        when(applications.findByIdAndCandidate_Id(9L, 7L)).thenReturn(Optional.of(application));
        when(publication.lockPost(1L)).thenReturn(application.getPost());
        when(lookups.findForSelection(any(), any())).thenReturn(List.of(LookupValue.builder().build()));
    }

    @Test
    void offerNeedsACompletedInterviewEvenAfterTheOnlyOneWasCancelled() {
        // Đơn vào INTERVIEW khi đặt lịch; hủy buổi duy nhất thì đơn vẫn INTERVIEW nhưng chưa phỏng vấn lần nào.
        BadRequestException exception = assertThrows(BadRequestException.class, () -> statusService.change(application,
                ApplicationStatus.OFFER, ApplicationActorType.EMPLOYER, employer, null, null, false, true));

        assertEquals(ErrorMessage.APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW, exception.getErrorMessage());
        assertEquals(ApplicationStatus.INTERVIEW, application.getStatus());
        assertEquals(Set.of(ApplicationStatus.REJECTED), statusService.employerTargets(application));
        verify(histories, never()).save(any());
    }

    @Test
    void offerNeedsAPassReviewOnTheLatestCompletedInterview() {
        givenLatestCompleted(InterviewResult.FAIL);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> statusService.change(application,
                ApplicationStatus.OFFER, ApplicationActorType.EMPLOYER, employer, null, null, false, true));

        assertEquals(ErrorMessage.APPLICATION_OFFER_REQUIRES_PASSED_INTERVIEW, exception.getErrorMessage());
    }

    @Test
    void completedInterviewWithoutReviewDoesNotUnlockOffer() {
        givenLatestCompleted(null);

        assertEquals(false, statusService.canOffer(application));
    }

    @Test
    void allowedNextStatusesHideOfferWhileAnInterviewIsOpen() {
        givenLatestCompleted(InterviewResult.PASS);
        assertEquals(Set.of(ApplicationStatus.OFFER, ApplicationStatus.REJECTED), statusService.employerTargets(application));

        when(interviews.existsOpenByApplicationId(9L)).thenReturn(true);
        assertEquals(Set.of(ApplicationStatus.REJECTED), statusService.employerTargets(application));
    }

    @Test
    void sendOfferMovesInterviewApplicationToOfferAndNotifiesCandidateOnce() {
        givenLatestCompleted(InterviewResult.PASS);
        when(users.getCurrentUserLogin()).thenReturn(employer);

        employerService.sendOffer(9L, offerRequest());

        assertEquals(ApplicationStatus.OFFER, application.getStatus());
        ArgumentCaptor<ApplicationOffer> saved = ArgumentCaptor.forClass(ApplicationOffer.class);
        verify(offers).saveAndFlush(saved.capture());
        assertEquals(OfferStatus.SENT, saved.getValue().getStatus());
        assertEquals("Onboard tại Hà Nội", saved.getValue().getNote());
        assertNotNull(saved.getValue().getSentAt());
        verify(events).publishEvent(new ApplicationEvent(9L, ApplicationHistoryAction.OFFER_SENT));
        verify(events, never()).publishEvent(new ApplicationEvent(9L, ApplicationHistoryAction.STATUS_CHANGED));
    }

    @Test
    void sendOfferRejectsDeadlineAfterTheStartDate() {
        when(users.getCurrentUserLogin()).thenReturn(employer);
        SendOfferRequest request = offerRequest();
        request.setExpiresAt(request.getStartDate().plusDays(2).atStartOfDay(ZONE).toInstant());

        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> employerService.sendOffer(9L, request));

        assertEquals(ErrorMessage.APPLICATION_OFFER_EXPIRES_AT_INVALID, exception.getErrorMessage());
    }

    @Test
    void sendOfferIsClosedForHiredApplication() {
        when(users.getCurrentUserLogin()).thenReturn(employer);
        application.setStatus(ApplicationStatus.HIRED);

        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> employerService.sendOffer(9L, offerRequest()));

        assertEquals(ErrorMessage.APPLICATION_OFFER_NOT_ALLOWED, exception.getErrorMessage());
    }

    @Test
    void employerCannotHireWithoutCandidateAcceptance() {
        when(users.getCurrentUserLogin()).thenReturn(employer);
        application.setStatus(ApplicationStatus.OFFER);

        BadRequestException exception = assertThrows(BadRequestException.class, () -> employerService.updateStatus(9L,
                new UpdateApplicationStatusRequest(ApplicationStatus.HIRED, null, null, false, 2L)));

        assertEquals(ErrorMessage.APPLICATION_INVALID_STATUS_TRANSITION, exception.getErrorMessage());
    }

    @Test
    void candidateAcceptsPendingOfferAndIsHired() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        ApplicationOffer offer = givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));

        candidateService.acceptOffer(9L, new RespondOfferRequest(null, 1L));

        assertEquals(ApplicationStatus.HIRED, application.getStatus());
        assertEquals(OfferStatus.ACCEPTED, offer.getStatus());
        assertNotNull(offer.getRespondedAt());
        verify(events).publishEvent(new ApplicationEvent(9L, ApplicationHistoryAction.OFFER_ACCEPTED));
    }

    @Test
    void acceptingLastOfferClosesCurrentRoundAndPost() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));
        RecruitmentRound round = RecruitmentRound.builder().post(application.getPost()).number(1).positions(1).build();
        when(rounds.findByPost_IdAndNumber(1L, 1)).thenReturn(Optional.of(round));
        when(applications.countByPost_IdAndRecruitmentRoundAndStatus(1L, 1, ApplicationStatus.HIRED))
                .thenReturn(1L);

        var response = candidateService.acceptOffer(9L, new RespondOfferRequest(null, 1L));

        assertEquals(org.backend.post.enums.PostStatus.CLOSED, application.getPost().getStatus());
        assertEquals("FILLED", round.getCloseReason());
        assertNotNull(round.getClosedAt());
        assertEquals(true, response.getPositionsFilled());
        verify(posts).save(application.getPost());
    }

    @Test
    void acceptingOldRoundOfferDoesNotCloseReopenedPost() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        application.getPost().setRecruitmentRound(2);
        givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));
        when(applications.countByPost_IdAndRecruitmentRoundAndStatus(1L, 2, ApplicationStatus.HIRED))
                .thenReturn(1L);

        var response = candidateService.acceptOffer(9L, new RespondOfferRequest(null, 1L));

        assertEquals(org.backend.post.enums.PostStatus.ACTIVE, application.getPost().getStatus());
        assertEquals(false, response.getPositionsFilled());
        verify(posts, never()).save(any());
    }

    @Test
    void expiredOfferCannotBeAccepted() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        givenPendingOffer(Instant.now().minus(1, ChronoUnit.MINUTES));

        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> candidateService.acceptOffer(9L, new RespondOfferRequest(null, 1L)));

        assertEquals(ErrorMessage.APPLICATION_OFFER_EXPIRED, exception.getErrorMessage());
        assertEquals(ApplicationStatus.OFFER, application.getStatus());
    }

    @Test
    void candidateCannotAnswerAnOfferVersionTheyHaveNotSeen() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> candidateService.acceptOffer(9L, new RespondOfferRequest(null, 0L)));

        assertEquals(ErrorMessage.APPLICATION_OFFER_MODIFIED, exception.getErrorMessage());
    }

    @Test
    void candidateDeclinesOfferAndApplicationIsRejectedWithOwnReason() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        ApplicationOffer offer = givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));

        candidateService.declineOffer(9L, new RespondOfferRequest(" Đã nhận việc nơi khác ", 1L));

        assertEquals(ApplicationStatus.REJECTED, application.getStatus());
        assertEquals("CANDIDATE_DECLINED_OFFER", application.getRejectionReasonCode());
        assertEquals(true, application.isRejectionShared());
        assertEquals(OfferStatus.DECLINED, offer.getStatus());
        assertEquals("Đã nhận việc nơi khác", offer.getDeclineReason());
        verify(events).publishEvent(new ApplicationEvent(9L, ApplicationHistoryAction.OFFER_DECLINED));
        verify(events, never()).publishEvent(new ApplicationEvent(9L, ApplicationHistoryAction.STATUS_CHANGED));
    }

    @Test
    void employerRejectingOfferApplicationCancelsPendingOffer() {
        when(users.getCurrentUserLogin()).thenReturn(employer);
        application.setStatus(ApplicationStatus.OFFER);
        ApplicationOffer offer = givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));

        employerService.updateStatus(9L, new UpdateApplicationStatusRequest(ApplicationStatus.REJECTED,
                "POSITION_FILLED", null, false, 2L));

        assertEquals(OfferStatus.CANCELLED, offer.getStatus());
        assertNull(offer.getRespondedAt());
    }

    @Test
    void withdrawingCancelsPendingOffer() {
        when(users.getCurrentUserLogin()).thenReturn(candidate);
        application.setStatus(ApplicationStatus.OFFER);
        ApplicationOffer offer = givenPendingOffer(Instant.now().plus(1, ChronoUnit.DAYS));

        candidateService.withdraw(9L, new WithdrawApplicationRequest(null, 2L));

        assertEquals(ApplicationStatus.WITHDRAWN, application.getStatus());
        assertEquals(OfferStatus.CANCELLED, offer.getStatus());
    }

    private void givenLatestCompleted(InterviewResult result) {
        Interview interview = Interview.builder().id(30L).status(InterviewStatus.COMPLETED).build();
        when(interviews.findFirstByApplication_IdAndStatusOrderByCreatedAtDescIdDesc(9L, InterviewStatus.COMPLETED))
                .thenReturn(Optional.of(interview));
        if (result != null) {
            when(feedbacks.findByInterview_Id(30L)).thenReturn(Optional.of(InterviewFeedback.builder().result(result).build()));
        }
    }

    private ApplicationOffer givenPendingOffer(Instant expiresAt) {
        ApplicationOffer offer = ApplicationOffer.builder().id(50L).application(application)
                .position("Backend Developer").salary(20_000_000L).startDate(LocalDate.now(ZONE).plusDays(30))
                .expiresAt(expiresAt).status(OfferStatus.SENT).sentAt(Instant.now()).version(1L).build();
        when(offers.findByApplication_Id(9L)).thenReturn(Optional.of(offer));
        return offer;
    }

    private SendOfferRequest offerRequest() {
        return SendOfferRequest.builder().position("Backend Developer").salary(20_000_000L)
                .startDate(LocalDate.now(ZONE).plusDays(30)).note(" Onboard tại Hà Nội ")
                .expiresAt(Instant.now().plus(3, ChronoUnit.DAYS)).version(2L).build();
    }
}

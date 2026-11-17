package org.backend.interview.service;

import org.backend.address.dto.request.AddressRequest;
import org.backend.address.entity.Address;
import org.backend.address.service.AddressService;
import org.backend.application.entity.Application;
import org.backend.application.enums.ApplicationActorType;
import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.service.ApplicationStatusService;
import org.backend.common.exception.BaseException;
import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ServiceUnavailableException;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.config.VideoSdkProperties;
import org.backend.interview.dto.request.InterviewRequest;
import org.backend.interview.dto.request.CancelInterviewRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.InterviewFeedbackRequest;
import org.backend.interview.dto.response.InterviewFeedbackResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewFeedback;
import org.backend.interview.enums.FeedbackNextStep;
import org.backend.interview.enums.InterviewAction;
import org.backend.interview.enums.InterviewResult;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.event.InterviewEvent;
import org.backend.interview.repository.InterviewCallEventRepository;
import org.backend.interview.repository.InterviewFeedbackRepository;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.repository.InterviewRescheduleRequestRepository;
import org.backend.interview.service.impl.EmployerInterviewServiceImpl;
import org.backend.interview.service.impl.InterviewSupport;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.backend.interview.service.InterviewFixtures.EMPLOYER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmployerInterviewServiceTest {
    private final InterviewRepository interviews = mock(InterviewRepository.class);
    private final InterviewFeedbackRepository feedbacks = mock(InterviewFeedbackRepository.class);
    private final InterviewRescheduleRequestRepository requests = mock(InterviewRescheduleRequestRepository.class);
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final ApplicationStatusService statusService = mock(ApplicationStatusService.class);
    private final InterviewConflictService conflicts = mock(InterviewConflictService.class);
    private final AddressService addresses = mock(AddressService.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final UserService users = mock(UserService.class);
    private final VideoSdkProperties videoSdk = new VideoSdkProperties();
    private EmployerInterviewService service;

    @BeforeEach
    void setUp() {
        InterviewSupport support = new InterviewSupport(new InterviewProperties(), requests, publisher);
        service = new EmployerInterviewServiceImpl(interviews, feedbacks, requests, mock(InterviewCallEventRepository.class),
                applications, statusService, conflicts, mock(InterviewCallService.class), support, addresses, videoSdk, users,
                mock(org.backend.payment.service.CallMinuteBillingService.class));
        when(users.getCurrentUserLogin()).thenReturn(EMPLOYER);
        when(interviews.saveAndFlush(any())).thenAnswer(invocation -> {
            Interview interview = invocation.getArgument(0);
            if (interview.getId() == null) interview.setId(31L);
            return interview;
        });
        when(feedbacks.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(addresses.save(any(), any())).thenAnswer(invocation -> {
            Address existing = invocation.getArgument(1);
            Address address = existing != null ? existing : InterviewFixtures.office();
            address.setDetailAddress(invocation.<AddressRequest>getArgument(0).getDetailAddress().trim());
            return address;
        });
    }

    @Test
    void upcomingSearchUsesNearestFirstSort() {
        when(interviews.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        InterviewFilterRequest filter = new InterviewFilterRequest();
        filter.setUpcoming(true);

        service.search(filter);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(interviews).findAll(any(Specification.class), pageable.capture());
        assertEquals(Sort.Direction.ASC, pageable.getValue().getSort().getOrderFor("scheduledAt").getDirection());
        assertEquals(true, filter.getUpcoming());
    }

    @Test
    void createNumbersRoundFromCompletedInterviewsAndMovesApplicationSilently() {
        Application application = InterviewFixtures.application(ApplicationStatus.REVIEWING);
        application.setRecruitmentRound(3);
        when(applications.findByIdAndPost_Employer_Id(15L, 4L)).thenReturn(Optional.of(application));
        when(interviews.countByApplication_IdAndStatus(15L, InterviewStatus.COMPLETED)).thenReturn(1L);

        var response = service.create(15L, onsite(Instant.now().plus(2, ChronoUnit.DAYS)));

        assertEquals(2, response.getRoundNo());
        assertEquals(3, response.getRecruitmentRound());
        assertEquals(InterviewStatus.SCHEDULED, response.getStatus());
        verify(statusService).change(application, ApplicationStatus.INTERVIEW, ApplicationActorType.EMPLOYER, EMPLOYER,
                null, null, false, false);
        ArgumentCaptor<InterviewEvent> event = ArgumentCaptor.forClass(InterviewEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertEquals(InterviewAction.INVITED, event.getValue().action());
    }

    @Test
    void createRejectsSecondOpenInterview() {
        when(applications.findByIdAndPost_Employer_Id(15L, 4L))
                .thenReturn(Optional.of(InterviewFixtures.application(ApplicationStatus.INTERVIEW)));
        when(interviews.existsOpenByApplicationId(15L)).thenReturn(true);

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.create(15L, onsite(Instant.now().plus(2, ChronoUnit.DAYS))));

        assertEquals(ErrorMessage.INTERVIEW_ALREADY_OPEN, exception.getErrorMessage());
        verify(interviews, never()).saveAndFlush(any());
    }

    @Test
    void createNextRoundRequiresNextRoundFeedbackOnLatestCompletedInterview() {
        when(applications.findByIdAndPost_Employer_Id(15L, 4L))
                .thenReturn(Optional.of(InterviewFixtures.application(ApplicationStatus.INTERVIEW)));
        Interview previous = latestInterview(InterviewStatus.COMPLETED);
        Instant later = Instant.now().plus(2, ChronoUnit.DAYS);

        assertError(ErrorMessage.INTERVIEW_NEXT_ROUND_NOT_DECIDED, () -> service.create(15L, onsite(later)));
        when(feedbacks.findByInterview_Id(30L)).thenReturn(Optional.of(savedFeedback(previous, FeedbackNextStep.DECIDE_LATER)));
        assertError(ErrorMessage.INTERVIEW_NEXT_ROUND_NOT_DECIDED, () -> service.create(15L, onsite(later)));
        verify(interviews, never()).saveAndFlush(any());

        when(feedbacks.findByInterview_Id(30L)).thenReturn(Optional.of(savedFeedback(previous, FeedbackNextStep.NEXT_ROUND)));
        when(interviews.countByApplication_IdAndStatus(15L, InterviewStatus.COMPLETED)).thenReturn(1L);
        var response = service.create(15L, onsite(later));

        assertEquals(2, response.getRoundNo());
        verify(statusService, never()).change(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean());
    }

    @Test
    void createReinviteAfterInterviewThatDidNotHappenNeedsNoFeedback() {
        when(applications.findByIdAndPost_Employer_Id(15L, 4L))
                .thenReturn(Optional.of(InterviewFixtures.application(ApplicationStatus.INTERVIEW)));
        latestInterview(InterviewStatus.NO_SHOW);

        var response = service.create(15L, onsite(Instant.now().plus(2, ChronoUnit.DAYS)));

        assertEquals(1, response.getRoundNo());
        verify(feedbacks, never()).findByInterview_Id(30L);
    }

    @Test
    void createValidatesApplicationTimeAndFormat() {
        when(applications.findByIdAndPost_Employer_Id(15L, 4L))
                .thenReturn(Optional.of(InterviewFixtures.application(ApplicationStatus.REVIEWING)));
        Instant later = Instant.now().plus(2, ChronoUnit.DAYS);

        assertError(ErrorMessage.INTERVIEW_TIME_INVALID, () -> service.create(15L, onsite(Instant.now().plus(9, ChronoUnit.MINUTES))));
        assertEquals(InterviewStatus.SCHEDULED,
                service.create(15L, onsite(Instant.now().plus(11, ChronoUnit.MINUTES))).getStatus());
        assertError(ErrorMessage.INTERVIEW_TIME_INVALID, () -> service.create(15L, onsite(Instant.now().plus(61, ChronoUnit.DAYS))));
        InterviewRequest noLocation = onsite(later);
        noLocation.setAddress(null);
        assertError(ErrorMessage.INTERVIEW_LOCATION_REQUIRED, () -> service.create(15L, noLocation));
        InterviewRequest online = onsite(later);
        online.setType(InterviewType.ONLINE);
        assertThrows(ServiceUnavailableException.class, () -> service.create(15L, online));

        when(applications.findByIdAndPost_Employer_Id(15L, 4L))
                .thenReturn(Optional.of(InterviewFixtures.application(ApplicationStatus.OFFER)));
        assertError(ErrorMessage.INTERVIEW_APPLICATION_NOT_ELIGIBLE, () -> service.create(15L, onsite(later)));
    }

    @Test
    void rescheduleResetsConfirmationReminderAndRoom() {
        Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Interview interview = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONLINE, start);
        interview.setConfirmedAt(Instant.now());
        interview.setReminderSentAt(Instant.now());
        interview.setVideosdkRoomId("old-room");
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));
        videoSdk.setApiKey("key");
        videoSdk.setSecret("secret");

        service.update(31L, update(InterviewType.ONLINE, start.plus(1, ChronoUnit.DAYS), null));

        assertEquals(InterviewStatus.SCHEDULED, interview.getStatus());
        assertNull(interview.getConfirmedAt());
        assertNull(interview.getReminderSentAt());
        assertNull(interview.getVideosdkRoomId());
        ArgumentCaptor<InterviewEvent> event = ArgumentCaptor.forClass(InterviewEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertEquals(InterviewAction.RESCHEDULED, event.getValue().action());
        assertEquals(List.of("old-room"), event.getValue().roomIdsToClose());
        verify(conflicts).check(eq(4L), eq(7L), any(), eq(45), eq(31L), eq(false));
    }

    @Test
    void changingAddressUpdatesSameAddressRowAndNotifiesCandidate() {
        Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Interview interview = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONSITE, start);
        Address current = interview.getAddress();
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));
        InterviewRequest request = update(InterviewType.ONSITE, start, null);
        request.getAddress().setDetailAddress(" Tầng 5, 1 Láng Hạ ");

        service.update(31L, request);

        assertEquals(InterviewStatus.CONFIRMED, interview.getStatus());
        assertEquals("Tầng 5, 1 Láng Hạ", interview.getAddress().getDetailAddress());
        verify(addresses).save(request.getAddress(), current);
        ArgumentCaptor<InterviewEvent> event = ArgumentCaptor.forClass(InterviewEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertEquals(InterviewAction.UPDATED, event.getValue().action());
    }

    @Test
    void cancellingLastUncompletedInterviewReturnsApplicationToReviewing() {
        Interview interview = InterviewFixtures.interview(InterviewStatus.SCHEDULED, InterviewType.ONSITE,
                Instant.now().plus(2, ChronoUnit.DAYS));
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));

        service.cancel(31L, new CancelInterviewRequest("Change of plans"));

        assertEquals(InterviewStatus.CANCELLED, interview.getStatus());
        verify(statusService).change(interview.getApplication(), ApplicationStatus.REVIEWING,
                ApplicationActorType.EMPLOYER, EMPLOYER, null, null, false, false);
    }

    @Test
    void cancellingInterviewKeepsStageWhenAnotherInterviewRemainsOpen() {
        Interview interview = InterviewFixtures.interview(InterviewStatus.SCHEDULED, InterviewType.ONSITE,
                Instant.now().plus(2, ChronoUnit.DAYS));
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));
        when(interviews.existsOpenByApplicationId(15L)).thenReturn(true);

        service.cancel(31L, new CancelInterviewRequest("Change of plans"));

        verify(statusService, never()).change(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean());
    }

    @Test
    void cancellingInterviewKeepsStageAfterEarlierCompletedInterview() {
        Interview interview = InterviewFixtures.interview(InterviewStatus.SCHEDULED, InterviewType.ONSITE,
                Instant.now().plus(2, ChronoUnit.DAYS));
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));
        when(interviews.countByApplication_IdAndStatus(15L, InterviewStatus.COMPLETED)).thenReturn(1L);

        service.cancel(31L, new CancelInterviewRequest("Change of plans"));

        verify(statusService, never()).change(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean());
    }

    @Test
    void switchingToOnlineDropsAddress() {
        Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Interview interview = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONSITE, start);
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));
        videoSdk.setApiKey("key");
        videoSdk.setSecret("secret");

        service.update(31L, update(InterviewType.ONLINE, start, null));

        assertNull(interview.getAddress());
        verify(addresses, never()).save(any(), any());
    }

    @Test
    void editingNotesKeepsStatusAndSkipsConflictCheck() {
        Instant start = Instant.now().plus(2, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        Interview interview = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONSITE, start);
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));

        service.update(31L, update(InterviewType.ONSITE, start, "Bring ID card"));

        assertEquals(InterviewStatus.CONFIRMED, interview.getStatus());
        assertEquals("Bring ID card", interview.getNoteForCandidate());
        verify(conflicts, never()).check(any(), any(), any(), anyInt(), any(), anyBoolean());
        ArgumentCaptor<InterviewEvent> event = ArgumentCaptor.forClass(InterviewEvent.class);
        verify(publisher).publishEvent(event.capture());
        assertEquals(InterviewAction.UPDATED, event.getValue().action());
    }

    @Test
    void completeIsOnlyAllowedAfterStart() {
        Interview interview = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONSITE,
                Instant.now().plus(1, ChronoUnit.HOURS));
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));

        assertError(ErrorMessage.INTERVIEW_NOT_STARTED,
                () -> service.complete(31L));
    }

    @Test
    void offerFeedbackMovesApplicationAndLocksResult() {
        Interview interview = completedInterview();
        when(feedbacks.findByInterview_Id(31L)).thenReturn(Optional.empty());

        InterviewFeedbackResponse response = service.saveFeedback(31L,
                feedback(InterviewResult.PASS, FeedbackNextStep.OFFER));

        assertTrue(response.getApplicationUpdated());
        assertNotNull(response.getAppliedToApplicationAt());
        verify(statusService).change(interview.getApplication(), ApplicationStatus.OFFER, ApplicationActorType.EMPLOYER,
                EMPLOYER, null, null, false, true);

        InterviewFeedback applied = InterviewFeedback.builder().interview(interview).author(EMPLOYER)
                .result(InterviewResult.PASS).nextStep(FeedbackNextStep.OFFER).appliedToApplicationAt(Instant.now()).build();
        when(feedbacks.findByInterview_Id(31L)).thenReturn(Optional.of(applied));
        assertError(ErrorMessage.INTERVIEW_FEEDBACK_RESULT_LOCKED,
                () -> service.saveFeedback(31L, feedback(InterviewResult.FAIL, FeedbackNextStep.REJECT)));
        service.saveFeedback(31L, feedback(InterviewResult.PASS, FeedbackNextStep.OFFER));
    }

    @Test
    void rejectFeedbackUsesFailedInterviewReason() {
        Interview interview = completedInterview();
        InterviewFeedbackRequest request = feedback(InterviewResult.FAIL, FeedbackNextStep.REJECT);
        request.setShareResultWithCandidate(true);

        service.saveFeedback(31L, request);

        verify(statusService).change(interview.getApplication(), ApplicationStatus.REJECTED, ApplicationActorType.EMPLOYER,
                EMPLOYER, "FAILED_INTERVIEW", null, true, true);
    }

    @Test
    void nextRoundFeedbackKeepsApplicationAndSuggestsNextRound() {
        completedInterview();

        InterviewFeedbackResponse response = service.saveFeedback(31L,
                feedback(InterviewResult.PASS, FeedbackNextStep.NEXT_ROUND));

        assertFalse(response.getApplicationUpdated());
        assertEquals(2, response.getNextRoundNo());
        assertNull(response.getAppliedToApplicationAt());
        verify(statusService, never()).change(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean());
    }

    @Test
    void feedbackValidatesStatusAndNextStep() {
        completedInterview();
        assertError(ErrorMessage.INTERVIEW_FEEDBACK_NEXT_STEP_INVALID,
                () -> service.saveFeedback(31L, feedback(InterviewResult.FAIL, FeedbackNextStep.OFFER)));

        Interview scheduled = InterviewFixtures.interview(InterviewStatus.SCHEDULED, InterviewType.ONSITE, Instant.now());
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(scheduled));
        assertError(ErrorMessage.INTERVIEW_FEEDBACK_NOT_ALLOWED,
                () -> service.saveFeedback(31L, feedback(InterviewResult.PASS, FeedbackNextStep.OFFER)));
    }

    @Test
    void feedbackOfOlderRoundDoesNotChangeApplication() {
        completedInterview();
        when(interviews.existsByApplication_IdAndIdGreaterThan(15L, 31L)).thenReturn(true);

        InterviewFeedbackResponse response = service.saveFeedback(31L, feedback(InterviewResult.PASS, FeedbackNextStep.OFFER));

        assertFalse(response.getApplicationUpdated());
        verify(statusService, never()).change(any(), any(), any(), any(), any(), any(), anyBoolean(), anyBoolean());
    }

    private Interview completedInterview() {
        Interview interview = InterviewFixtures.interview(InterviewStatus.COMPLETED, InterviewType.ONSITE,
                Instant.now().minus(1, ChronoUnit.HOURS));
        when(interviews.findByIdAndEmployer_Id(31L, 4L)).thenReturn(Optional.of(interview));
        when(interviews.existsByApplication_IdAndIdGreaterThan(anyLong(), anyLong())).thenReturn(false);
        return interview;
    }

    private Interview latestInterview(InterviewStatus status) {
        Interview interview = InterviewFixtures.interview(status, InterviewType.ONSITE, Instant.now().minus(1, ChronoUnit.DAYS));
        interview.setId(30L);
        when(interviews.findFirstByApplication_IdOrderByCreatedAtDescIdDesc(15L)).thenReturn(Optional.of(interview));
        return interview;
    }

    private static InterviewFeedback savedFeedback(Interview interview, FeedbackNextStep nextStep) {
        return InterviewFeedback.builder().interview(interview).author(EMPLOYER)
                .result(InterviewResult.PASS).nextStep(nextStep).build();
    }

    private static InterviewRequest onsite(Instant scheduledAt) {
        return new InterviewRequest(InterviewType.ONSITE, scheduledAt, 45, "HR",
                InterviewFixtures.officeRequest(), null, null, false);
    }

    private static InterviewRequest update(InterviewType type, Instant scheduledAt, String note) {
        InterviewRequest request = new InterviewRequest();
        request.setType(type);
        request.setScheduledAt(scheduledAt);
        request.setDurationMinutes(45);
        request.setAddress(type == InterviewType.ONSITE ? InterviewFixtures.officeRequest() : null);
        request.setNoteForCandidate(note);
        return request;
    }

    private static InterviewFeedbackRequest feedback(InterviewResult result, FeedbackNextStep nextStep) {
        return new InterviewFeedbackRequest(4, 5, null, "Good", result, nextStep, false);
    }

    private static void assertError(ErrorMessage expected, Executable executable) {
        BaseException exception = assertThrows(BaseException.class, executable);
        assertEquals(expected, exception.getErrorMessage());
    }
}

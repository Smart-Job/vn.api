package org.backend.interview.service;

import org.backend.common.exception.BaseException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.config.InterviewProperties;
import org.backend.interview.dto.request.DeclineInterviewRequest;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.dto.request.RescheduleRequestCreateRequest;
import org.backend.interview.entity.Interview;
import org.backend.interview.entity.InterviewRescheduleRequest;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.enums.RescheduleRequestStatus;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.repository.InterviewRescheduleRequestRepository;
import org.backend.interview.service.impl.InterviewServiceImpl;
import org.backend.interview.service.impl.InterviewSupport;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.backend.interview.service.InterviewFixtures.CANDIDATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InterviewServiceTest {
    private final InterviewRepository interviews = mock(InterviewRepository.class);
    private final InterviewRescheduleRequestRepository requests = mock(InterviewRescheduleRequestRepository.class);
    private final InterviewConflictService conflicts = mock(InterviewConflictService.class);
    private final UserService users = mock(UserService.class);
    private final Instant start = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    private InterviewService service;
    private Interview interview;

    @BeforeEach
    void setUp() {
        InterviewProperties properties = new InterviewProperties();
        service = new InterviewServiceImpl(interviews, requests, conflicts, mock(InterviewCallService.class),
                new InterviewSupport(properties, requests, mock(ApplicationEventPublisher.class)), properties, users,
                mock(org.backend.payment.service.CallMinuteBillingService.class));
        interview = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONLINE, start);
        when(users.getCurrentUserLogin()).thenReturn(CANDIDATE);
        when(interviews.findByIdAndCandidate_Id(31L, 7L)).thenReturn(Optional.of(interview));
        when(interviews.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void candidateSearchKeepsKeywordAndNeedsActionAndReturnsActionFlag() {
        interview.setStatus(InterviewStatus.SCHEDULED);
        when(interviews.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(interview)));
        when(requests.findByInterview_IdInAndStatus(any(), eq(RescheduleRequestStatus.PENDING)))
                .thenReturn(List.of());
        when(requests.countByInterviewIds(any())).thenReturn(List.of());
        InterviewFilterRequest filter = new InterviewFilterRequest();
        filter.setKeyword("Smart Co");
        filter.setNeedsAction(true);

        var result = service.search(filter);

        assertEquals("Smart Co", filter.getKeyword());
        assertEquals(true, filter.getNeedsAction());
        assertEquals(true, result.getItems().getFirst().getNeedsAction());
    }

    @Test
    void candidateDetailNeedsActionExcludesPendingRescheduleAndConfirmedInterview() {
        interview.setStatus(InterviewStatus.SCHEDULED);
        assertEquals(true, service.get(31L).getNeedsAction());

        InterviewRescheduleRequest pending = InterviewRescheduleRequest.builder()
                .id(5L).interview(interview).status(RescheduleRequestStatus.PENDING).build();
        when(requests.findFirstByInterview_IdAndStatus(31L, RescheduleRequestStatus.PENDING))
                .thenReturn(Optional.of(pending));
        assertEquals(false, service.get(31L).getNeedsAction());

        when(requests.findFirstByInterview_IdAndStatus(31L, RescheduleRequestStatus.PENDING))
                .thenReturn(Optional.empty());
        interview.setStatus(InterviewStatus.CONFIRMED);
        assertEquals(false, service.get(31L).getNeedsAction());
    }

    @Test
    void proposingTimesStoresPreviousStatus() {
        service.requestReschedule(31L, proposal(start.plus(1, ChronoUnit.DAYS), start.plus(2, ChronoUnit.DAYS)));

        ArgumentCaptor<InterviewRescheduleRequest> saved = ArgumentCaptor.forClass(InterviewRescheduleRequest.class);
        verify(requests).saveAndFlush(saved.capture());
        assertEquals(InterviewStatus.CONFIRMED, saved.getValue().getFromStatus());
        assertEquals(start, saved.getValue().getOriginalScheduledAt());
        assertEquals(2, saved.getValue().getProposedTimes().size());
        assertEquals(InterviewStatus.RESCHEDULE_REQUESTED, interview.getStatus());
        verify(conflicts).check(eq(null), eq(7L), any(), eq(45), eq(31L), eq(false));
    }

    @Test
    void proposalRejectsDuplicatesCurrentTimeAndUsedUpLimit() {
        Instant other = start.plus(1, ChronoUnit.DAYS);
        assertError(ErrorMessage.INTERVIEW_TIME_INVALID, () -> service.requestReschedule(31L, proposal(other, other)));
        assertError(ErrorMessage.INTERVIEW_TIME_INVALID, () -> service.requestReschedule(31L, proposal(start)));
        assertError(ErrorMessage.INTERVIEW_TIME_INVALID,
                () -> service.requestReschedule(31L, proposal(Instant.now().plusSeconds(60))));

        when(requests.countByInterview_Id(31L)).thenReturn(2L);
        assertError(ErrorMessage.INTERVIEW_RESCHEDULE_LIMIT_REACHED, () -> service.requestReschedule(31L, proposal(other)));
        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    void proposalIsNotAllowedAfterStart() {
        interview.setScheduledAt(Instant.now().minus(5, ChronoUnit.MINUTES));

        assertError(ErrorMessage.INTERVIEW_RESCHEDULE_NOT_ALLOWED,
                () -> service.requestReschedule(31L, proposal(start)));
    }

    @Test
    void withdrawRestoresStatusBeforeProposal() {
        interview.setStatus(InterviewStatus.RESCHEDULE_REQUESTED);
        InterviewRescheduleRequest pending = InterviewRescheduleRequest.builder().id(5L).interview(interview)
                .proposedTimes(List.of(start.plus(1, ChronoUnit.DAYS))).fromStatus(InterviewStatus.CONFIRMED)
                .status(RescheduleRequestStatus.PENDING).build();
        when(requests.findFirstByInterview_IdAndStatus(31L, RescheduleRequestStatus.PENDING)).thenReturn(Optional.of(pending));

        service.withdrawReschedule(31L);

        assertEquals(InterviewStatus.CONFIRMED, interview.getStatus());
        assertEquals(RescheduleRequestStatus.WITHDRAWN, pending.getStatus());
    }

    @Test
    void declineAfterConfirmationIsFlaggedAndClosesPendingProposal() {
        interview.setStatus(InterviewStatus.RESCHEDULE_REQUESTED);
        interview.setVideosdkRoomId("room-1");
        InterviewRescheduleRequest pending = InterviewRescheduleRequest.builder().id(5L).interview(interview)
                .fromStatus(InterviewStatus.CONFIRMED).status(RescheduleRequestStatus.PENDING).build();
        when(requests.findFirstByInterview_IdAndStatus(31L, RescheduleRequestStatus.PENDING)).thenReturn(Optional.of(pending));

        service.decline(31L, new DeclineInterviewRequest("Busy"));

        assertEquals(InterviewStatus.DECLINED, interview.getStatus());
        assertTrue(interview.isDeclinedAfterConfirm());
        assertEquals(RescheduleRequestStatus.CLOSED, pending.getStatus());
    }

    @Test
    void confirmRequiresScheduledStatus() {
        assertError(ErrorMessage.INTERVIEW_INVALID_STATUS_TRANSITION, () -> service.confirm(31L));

        interview.setStatus(InterviewStatus.SCHEDULED);
        service.confirm(31L);
        assertEquals(InterviewStatus.CONFIRMED, interview.getStatus());
    }

    private static RescheduleRequestCreateRequest proposal(Instant... times) {
        return new RescheduleRequestCreateRequest(List.of(times), "Exam", false);
    }

    private static void assertError(ErrorMessage expected, Executable executable) {
        BaseException exception = assertThrows(BaseException.class, executable);
        assertEquals(expected, exception.getErrorMessage());
    }
}

package org.backend.interview.service;

import org.backend.common.exception.ConflictException;
import org.backend.common.exception.ErrorMessage;
import org.backend.interview.dto.response.InterviewConflictResponse;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.ConflictSide;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.enums.InterviewType;
import org.backend.interview.repository.InterviewRepository;
import org.backend.interview.service.impl.InterviewConflictServiceImpl;
import org.backend.user.entity.User;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InterviewConflictServiceTest {
    private final InterviewRepository interviews = mock(InterviewRepository.class);
    private final InterviewConflictService service = new InterviewConflictServiceImpl(interviews);
    private final Instant start = Instant.parse("2026-10-20T02:00:00Z");

    @Test
    void employerSeesOwnInterviewsButOnlyTimeOfOtherCompanies() {
        Interview own = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONLINE, start);
        Interview elsewhere = InterviewFixtures.interview(InterviewStatus.SCHEDULED, InterviewType.ONSITE,
                start.plus(30, ChronoUnit.MINUTES));
        elsewhere.setId(99L);
        elsewhere.setEmployer(User.builder().id(50L).build());
        when(interviews.findOverlapping(any(), eq(4L), eq(7L), any(), any(), eq(0L))).thenReturn(List.of(own, elsewhere));

        List<InterviewConflictResponse> conflicts = service.find(4L, 7L, start, start.plus(45, ChronoUnit.MINUTES), null);

        assertEquals(ConflictSide.EMPLOYER, conflicts.get(0).getSide());
        assertEquals(31L, conflicts.get(0).getInterviewId());
        assertEquals("Nguyen Van A", conflicts.get(0).getCandidateName());
        assertEquals("Java Developer", conflicts.get(0).getPostTitle());
        InterviewConflictResponse hidden = conflicts.get(1);
        assertEquals(ConflictSide.CANDIDATE, hidden.getSide());
        assertNull(hidden.getInterviewId());
        assertNull(hidden.getPostTitle());
        assertNull(hidden.getCompanyName());
        assertEquals(start.plus(30, ChronoUnit.MINUTES), hidden.getStartAt());
    }

    @Test
    void candidateSeesOwnCompanyAndPost() {
        Interview own = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONLINE, start);
        when(interviews.findOverlapping(any(), eq(null), eq(7L), any(), any(), eq(31L))).thenReturn(List.of(own));

        InterviewConflictResponse conflict = service.find(null, 7L, start, start.plusSeconds(60), 31L).get(0);

        assertEquals(ConflictSide.CANDIDATE, conflict.getSide());
        assertEquals("Smart Co", conflict.getCompanyName());
        assertEquals("Java Developer", conflict.getPostTitle());
    }

    @Test
    void checkThrowsWithConflictListUnlessConfirmed() {
        Interview own = InterviewFixtures.interview(InterviewStatus.CONFIRMED, InterviewType.ONLINE, start);
        when(interviews.findOverlapping(any(), eq(4L), eq(7L), any(), any(), eq(0L))).thenReturn(List.of(own));

        ConflictException exception = assertThrows(ConflictException.class,
                () -> service.check(4L, 7L, List.of(start, start.plusSeconds(600)), 45, null, false));

        assertEquals(ErrorMessage.INTERVIEW_SCHEDULE_CONFLICT, exception.getErrorMessage());
        assertEquals(1, ((List<?>) ((Map<?, ?>) exception.getData()).get("conflicts")).size());
        service.check(4L, 7L, List.of(start), 45, null, true);
    }
}

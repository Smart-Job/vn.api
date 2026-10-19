package org.backend.interview;

import org.backend.application.dto.response.ApplicationInterviewSummaryResponse;
import org.backend.application.enums.ApplicationStatus;
import org.backend.interview.entity.Interview;
import org.backend.interview.enums.FeedbackNextStep;
import org.backend.interview.enums.InterviewResult;
import org.backend.interview.enums.InterviewStatus;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterviewRulesTest {

    @Test
    void statusTransitionsFollowTheTable() {
        assertEquals(EnumSet.of(InterviewStatus.SCHEDULED, InterviewStatus.CONFIRMED, InterviewStatus.RESCHEDULE_REQUESTED,
                        InterviewStatus.DECLINED, InterviewStatus.CANCELLED, InterviewStatus.COMPLETED, InterviewStatus.NO_SHOW),
                InterviewStatus.SCHEDULED.targets());
        assertEquals(EnumSet.of(InterviewStatus.SCHEDULED, InterviewStatus.RESCHEDULE_REQUESTED, InterviewStatus.DECLINED,
                        InterviewStatus.CANCELLED, InterviewStatus.COMPLETED, InterviewStatus.NO_SHOW),
                InterviewStatus.CONFIRMED.targets());
        assertEquals(EnumSet.of(InterviewStatus.SCHEDULED, InterviewStatus.CONFIRMED, InterviewStatus.DECLINED,
                InterviewStatus.CANCELLED), InterviewStatus.RESCHEDULE_REQUESTED.targets());
        for (InterviewStatus terminal : EnumSet.of(InterviewStatus.DECLINED, InterviewStatus.CANCELLED,
                InterviewStatus.COMPLETED, InterviewStatus.NO_SHOW)) {
            assertTrue(terminal.isTerminal());
            assertTrue(terminal.targets().isEmpty());
            assertFalse(terminal.canJoin());
        }
        assertFalse(InterviewStatus.RESCHEDULE_REQUESTED.canJoin());
        assertFalse(InterviewStatus.RESCHEDULE_REQUESTED.canTransitionTo(InterviewStatus.COMPLETED));
        assertTrue(InterviewStatus.RESCHEDULE_REQUESTED.isOpen());
    }

    @Test
    void nextStepMustMatchResult() {
        assertTrue(FeedbackNextStep.NEXT_ROUND.allows(InterviewResult.PASS));
        assertTrue(FeedbackNextStep.OFFER.allows(InterviewResult.PASS));
        assertFalse(FeedbackNextStep.OFFER.allows(InterviewResult.FAIL));
        assertTrue(FeedbackNextStep.REJECT.allows(InterviewResult.FAIL));
        assertFalse(FeedbackNextStep.REJECT.allows(InterviewResult.PASS));
        assertTrue(FeedbackNextStep.DECIDE_LATER.allows(InterviewResult.PASS));
        assertTrue(FeedbackNextStep.DECIDE_LATER.allows(InterviewResult.FAIL));
    }

    @Test
    void summaryCountsRoundsAndExposesLatestInterview() {
        Interview declined = interview(31L, 1, InterviewStatus.DECLINED);
        Interview completed = interview(34L, 1, InterviewStatus.COMPLETED);

        ApplicationInterviewSummaryResponse summary = ApplicationInterviewSummaryResponse.from(
                ApplicationStatus.INTERVIEW, List.of(declined, completed));

        assertEquals(1, summary.getCompletedRounds());
        assertEquals(1, summary.getCurrentRoundNo());
        assertNull(summary.getOpenInterviewId());
        assertEquals(34L, summary.getLatestInterviewId());
        assertEquals(InterviewStatus.COMPLETED, summary.getLatestInterviewStatus());
    }

    @Test
    void summaryPointsToOpenInterview() {
        Interview completed = interview(34L, 1, InterviewStatus.COMPLETED);
        Interview open = interview(40L, 2, InterviewStatus.SCHEDULED);

        ApplicationInterviewSummaryResponse summary = ApplicationInterviewSummaryResponse.from(
                ApplicationStatus.INTERVIEW, List.of(completed, open));

        assertEquals(40L, summary.getOpenInterviewId());
        assertEquals(2, summary.getCurrentRoundNo());
        assertEquals(InterviewStatus.SCHEDULED, summary.getLatestInterviewStatus());
        assertNull(ApplicationInterviewSummaryResponse.from(ApplicationStatus.REVIEWING, List.of()));
    }

    private static Interview interview(Long id, int roundNo, InterviewStatus status) {
        return Interview.builder().id(id).roundNo(roundNo).status(status).build();
    }
}

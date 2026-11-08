package org.backend.application.service;

import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationAiAssessmentRepository;
import org.backend.application.repository.ApplicationNoteRepository;
import org.backend.application.repository.ApplicationOfferRepository;
import org.backend.application.repository.ApplicationRepository;
import org.backend.application.repository.ApplicationStatusHistoryRepository;
import org.backend.application.service.impl.EmployerApplicationServiceImpl;
import org.backend.common.exception.BadRequestException;
import org.backend.interview.repository.InterviewRepository;
import org.backend.resume.service.ResumeService;
import org.backend.user.entity.User;
import org.backend.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmployerApplicationOverviewTest {
    private final ApplicationRepository applications = mock(ApplicationRepository.class);
    private final UserService users = mock(UserService.class);
    private final EmployerApplicationService service = new EmployerApplicationServiceImpl(
            applications, mock(ApplicationStatusHistoryRepository.class), mock(ApplicationNoteRepository.class),
            mock(ApplicationStatusService.class), mock(InterviewRepository.class), mock(ResumeService.class),
            users, mock(ApplicationEventPublisher.class), mock(ApplicationOfferRepository.class),
            mock(ApplicationAiAssessmentRepository.class));

    @Test
    void overviewCountsOnlyMatchingKeywordAndApplicationDates() {
        Instant from = Instant.parse("2026-09-01T00:00:00Z");
        Instant to = Instant.parse("2026-09-30T23:59:59Z");
        when(users.getCurrentUserLogin()).thenReturn(User.builder().id(7L).build());
        when(applications.countByStatus(7L, 42L, 2, "%nguyễn%", from, to))
                .thenReturn(List.<Object[]>of(new Object[]{ApplicationStatus.HIRED, 1L},
                        new Object[]{ApplicationStatus.APPLIED, 2L}));

        var overview = service.overview(42L, 2, " Nguyễn ", from, to);

        assertEquals(3L, overview.getTotal());
        assertEquals(1L, overview.getByStatus().get(ApplicationStatus.HIRED));
        assertEquals(0L, overview.getByStatus().get(ApplicationStatus.OFFER));
        verify(applications).countByStatus(7L, 42L, 2, "%nguyễn%", from, to);
    }

    @Test
    void overviewRejectsReversedApplicationDateRange() {
        assertThrows(BadRequestException.class, () -> service.overview(null, null, null,
                Instant.parse("2026-09-30T00:00:00Z"), Instant.parse("2026-09-01T00:00:00Z")));
    }
}

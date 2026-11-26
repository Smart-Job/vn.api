package org.backend.dashboard;

import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.payment.service.PaymentAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = 15)
public class EmployerDashboardReadService {
    private final EmployerDashboardReadRepository repository;
    private final PaymentAccess access;
    private final Clock clock;

    public EmployerDashboardReadService(
            EmployerDashboardReadRepository repository,
            PaymentAccess access,
            Clock clock) {
        this.repository = repository;
        this.access = access;
        this.clock = clock;
    }

    public EmployerDashboardDetails.Tasks tasks(int previewLimit) {
        if (previewLimit < 1 || previewLimit > 20) {
            throw new BadRequestException("previewLimit must be between 1 and 20");
        }
        PaymentAccess.Actor employer = access.currentEmployer();
        Instant now = clock.instant();
        Instant expiringBefore = now.plus(7, ChronoUnit.DAYS);
        return repository.tasks(employer.companyId(), employer.user().getId(), now, expiringBefore, previewLimit);
    }

    public EmployerDashboardDetails.Applications applications(
            LocalDate from, LocalDate to, DashboardPeriod.GroupBy groupBy, Long postId, Integer recruitmentRound) {
        PaymentAccess.Actor employer = access.currentEmployer();
        Instant now = clock.instant();
        DashboardPeriod period = DashboardPeriod.resolve(from, to, groupBy, now);
        validatePostSelection(employer, postId, recruitmentRound);
        return repository.applications(employer.companyId(), employer.user().getId(), postId, recruitmentRound, period, now);
    }

    public PageResponse<EmployerDashboardDetails.Performance> performance(
            Long postId, Integer recruitmentRound, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BadRequestException("page must be >= 0; size must be between 1 and 100");
        }
        PaymentAccess.Actor employer = access.currentEmployer();
        validatePostSelection(employer, postId, recruitmentRound);
        return repository.performance(
                employer.companyId(), employer.user().getId(), postId, recruitmentRound, page, size, clock.instant());
    }

    private void validatePostSelection(PaymentAccess.Actor employer, Long postId, Integer recruitmentRound) {
        if (recruitmentRound != null && (postId == null || recruitmentRound < 1)) {
            throw new BadRequestException("recruitmentRound requires postId and must be >= 1");
        }
        if (postId == null) {
            return;
        }
        if (!repository.ownsPost(employer.companyId(), employer.user().getId(), postId)) {
            throw new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND);
        }
        if (recruitmentRound != null && !repository.hasRound(postId, recruitmentRound)) {
            throw new ResourceNotFoundException("Recruitment round not found");
        }
    }
}

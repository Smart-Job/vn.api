package org.backend.dashboard;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.common.response.PageResponse;
import org.backend.payment.service.PaymentAccess;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ,timeout=15)
public class EmployerDashboardReadService {
    private final EmployerDashboardReadRepository repository;
    private final PaymentAccess access;
    private final Clock clock;

    public EmployerDashboardDetails.Tasks tasks(int previewLimit) {
        if(previewLimit<1 || previewLimit>20) throw new BadRequestException("previewLimit must be between 1 and 20");
        var actor=access.currentEmployer();
        var now=clock.instant();
        return repository.tasks(actor.companyId(),actor.user().getId(),now,now.plus(7,ChronoUnit.DAYS),previewLimit);
    }

    public EmployerDashboardDetails.Applications applications(LocalDate from,LocalDate to,
            DashboardPeriod.GroupBy groupBy,Long postId,Integer recruitmentRound) {
        var actor=access.currentEmployer();
        var now=clock.instant();
        var period=DashboardPeriod.resolve(from,to,groupBy,now);
        requireSelection(actor,postId,recruitmentRound);
        return repository.applications(actor.companyId(),actor.user().getId(),postId,recruitmentRound,period,now);
    }

    public PageResponse<EmployerDashboardDetails.Performance> performance(Long postId,Integer recruitmentRound,int page,int size) {
        if(page<0 || size<1 || size>100) throw new BadRequestException("page must be >= 0; size must be between 1 and 100");
        var actor=access.currentEmployer();
        requireSelection(actor,postId,recruitmentRound);
        return repository.performance(actor.companyId(),actor.user().getId(),postId,recruitmentRound,page,size,clock.instant());
    }

    private void requireSelection(PaymentAccess.Actor actor,Long postId,Integer round) {
        if(round!=null && (postId==null || round<1)) throw new BadRequestException("recruitmentRound requires postId and must be >= 1");
        if(postId==null) return;
        if(!repository.ownsPost(actor.companyId(),actor.user().getId(),postId))
            throw new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND);
        if(round!=null && !repository.hasRound(postId,round))
            throw new ResourceNotFoundException("Recruitment round not found");
    }
}

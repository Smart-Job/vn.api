package org.backend.dashboard;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.entity.Company;
import org.backend.payment.service.PaymentAccess;
import org.backend.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmployerDashboardReadServiceTest {
    private final EmployerDashboardReadRepository repository=mock(EmployerDashboardReadRepository.class);
    private final PaymentAccess access=mock(PaymentAccess.class);
    private final Instant now=Instant.parse("2026-11-09T02:00:00Z");
    private final EmployerDashboardReadService service=new EmployerDashboardReadService(
            repository,access,Clock.fixed(now,ZoneOffset.UTC));

    @BeforeEach void actor() {
        when(access.currentEmployer()).thenReturn(new PaymentAccess.Actor(
                User.builder().id(7L).build(),Company.builder().id(3L).build()));
    }

    @Test void roundCannotBeUsedAcrossUnrelatedPosts() {
        assertThrows(BadRequestException.class,()->service.applications(null,null,null,null,2));
        verifyNoInteractions(repository);
    }
    @Test void foreignPostIsRejectedBeforeAnyStatisticsAreRead() {
        assertThrows(ResourceNotFoundException.class,()->service.performance(50L,null,0,20));
        verify(repository).ownsPost(3,7,50);
        verifyNoMoreInteractions(repository);
    }
    @Test void historicalRoundMustExistAndUsesCallerScope() {
        when(repository.ownsPost(3,7,50)).thenReturn(true);
        when(repository.hasRound(50,1)).thenReturn(true);
        service.applications(LocalDate.of(2026,10,1),LocalDate.of(2026,10,31),DashboardPeriod.GroupBy.DAY,50L,1);
        verify(repository).applications(eq(3L),eq(7L),eq(50L),eq(1),
                argThat(p->p.fromInclusive().equals(Instant.parse("2026-09-30T17:00:00Z"))
                        && p.toExclusive().equals(Instant.parse("2026-10-31T17:00:00Z"))),eq(now));
    }
    @Test void futureDateAndInvalidPageAreRejected() {
        assertThrows(BadRequestException.class,()->service.applications(LocalDate.of(2026,11,9),
                LocalDate.of(2026,11,10),null,null,null));
        assertThrows(BadRequestException.class,()->service.performance(null,null,-1,20));
        verifyNoInteractions(repository);
    }
}

package org.backend.dashboard;

import org.backend.application.enums.ApplicationStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.enums.PostStatus;
import org.backend.user.enums.UserRole;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record DashboardResponse<T>(Instant generatedAt, Period period, T summary, List<TrendPoint> series) {
    public record Period(LocalDate from, LocalDate to, String zoneId, DashboardPeriod.GroupBy groupBy,
                         Instant fromInclusive, Instant toExclusive) {
        public static Period from(DashboardPeriod period) {
            return new Period(period.from(), period.to(), period.zoneId(), period.groupBy(),
                    period.fromInclusive(), period.toExclusive());
        }
    }
    public record TrendPoint(LocalDate bucketStart, LocalDate bucketEndExclusive, long count) { }
    public record Accounts(long total, Map<UserRole, Long> byRole, long locked, long emailUnverified,
                           long newInPeriod, Map<UserRole, Long> newByRole) { }
    public record Companies(long total, Map<CompanyVerificationStatus, Long> byVerificationStatus,
                            long newInPeriod, long pendingVerificationRequests,
                            List<PendingCompanyRequest> oldestPendingRequests) { }
    public record PendingCompanyRequest(long requestId, long companyId, String companyName,
                                        Instant submittedAt, String detailPath) { }
    public record Posts(long total, Map<PostStatus, Long> byStatus, long newInPeriod,
                        long visibleNow, Map<PostModerationStatus, Long> byModerationStatus,
                        long pendingReview, List<PendingPost> oldestPendingByCreatedAt,
                        long publicationHeld, long legacyRejectionHeld, long visibleHighRiskNow) { }
    public record PendingPost(long postId, String title, long companyId, String companyName,
                              Instant createdAt, String detailPath) { }
    /** cohortByStatus is the CURRENT status of non-deleted applications CREATED in the selected period. */
    public record Applications(long total, Map<ApplicationStatus, Long> currentByStatus,
                               long newInPeriod, Map<ApplicationStatus, Long> cohortByStatus) { }
}

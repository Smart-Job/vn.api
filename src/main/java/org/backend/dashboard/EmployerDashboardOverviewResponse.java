package org.backend.dashboard;

import org.backend.application.enums.ApplicationStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.enums.PostStatus;

import java.util.Map;

/** Read-only totals used by the employer home dashboard. */
public record EmployerDashboardOverviewResponse(
        Long companyId,
        String companyName,
        CompanyVerificationStatus companyVerificationStatus,
        long totalPosts,
        Map<PostStatus, Long> postsByStatus,
        long totalApplications,
        Map<ApplicationStatus, Long> applicationsByStatus,
        long upcomingInterviews) {
}

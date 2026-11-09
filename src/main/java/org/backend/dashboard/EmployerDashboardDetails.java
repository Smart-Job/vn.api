package org.backend.dashboard;

import java.time.Instant;
import java.util.List;
import org.backend.application.enums.ApplicationStatus;
import org.backend.interview.enums.InterviewStatus;
import org.backend.post.dto.response.RecruitmentRoundResponse;
import org.backend.post.enums.PostStatus;
import io.swagger.v3.oas.annotations.media.Schema;

/** Company-owned dashboard data. Current tasks and round totals do not use the chart date filter. */
public final class EmployerDashboardDetails {
    private EmployerDashboardDetails() {}

    @Schema(name="EmployerDashboardTasks")
    public record Tasks(Instant generatedAt, long companyId, long newApplications,
                        long upcomingInterviews, long expiringPosts, int expiringWithinDays,
                        List<NewApplication> recentApplications,
                        List<UpcomingInterview> nextInterviews, List<ExpiringPost> soonExpiringPosts) {}

    @Schema(name="EmployerDashboardApplicationPreview")
    public record NewApplication(long applicationId, long postId, String postTitle, int recruitmentRound,
                                 String candidateName, Instant appliedAt, ApplicationStatus status) {}

    @Schema(name="EmployerDashboardInterviewPreview")
    public record UpcomingInterview(long interviewId, long applicationId, long postId, String postTitle,
                                    int recruitmentRound, int interviewRoundNo, String candidateName,
                                    Instant scheduledAt, Instant endsAt, InterviewStatus status) {}

    @Schema(name="EmployerDashboardExpiringPost")
    public record ExpiringPost(long postId, String title, int recruitmentRound, Instant expiresAt) {}

    @Schema(name="EmployerDashboardApplications")
    public record Applications(Instant generatedAt, long companyId, Long postId, Integer recruitmentRound,
                               DashboardResponse.Period period, long total,
                               List<DashboardResponse.TrendPoint> series) {}

    @Schema(name="EmployerDashboardPostPerformance")
    public record Performance(long postId, String title, PostStatus postStatus,
                              RecruitmentRoundResponse round, long applications, long hired,
                              int remainingPositions, boolean acceptingApplications, Instant expiresAt) {}
}

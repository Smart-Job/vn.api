package org.backend.dashboard;

import org.backend.application.permissions.ApplicationPermission;
import org.backend.common.exception.BadRequestException;
import org.backend.company.permissions.CompanyPermission;
import org.backend.permission.permissions.UserPermission;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.PostPublicationPolicy;
import org.backend.post.service.AdminPostRiskSpecification;
import org.backend.role.service.AdminAccessPolicy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, timeout = 15)
public class AdminDashboardService {
    private final AdminDashboardRepository repository;
    private final AdminAccessPolicy access;
    private final EmployerPostRepository posts;

    public AdminDashboardService(
            AdminDashboardRepository repository,
            AdminAccessPolicy access,
            EmployerPostRepository posts) {
        this.repository = repository;
        this.access = access;
        this.posts = posts;
    }

    public DashboardResponse<DashboardResponse.Accounts> accounts(
            LocalDate from, LocalDate to, DashboardPeriod.GroupBy groupBy) {
        access.requireAdmin(UserPermission.INTERNAL_USER_READ);
        Instant now = Instant.now();
        DashboardPeriod period = DashboardPeriod.resolve(from, to, groupBy, now);
        DashboardResponse.Accounts summary = repository.accounts(period);
        List<DashboardResponse.TrendPoint> series =
                period.series(repository.trend(AdminDashboardRepository.Resource.ACCOUNTS, period));
        return new DashboardResponse<>(now, DashboardResponse.Period.from(period), summary, series);
    }

    public DashboardResponse<DashboardResponse.Companies> companies(LocalDate from, LocalDate to,
            DashboardPeriod.GroupBy groupBy, int pendingLimit) {
        access.requireAdmin(CompanyPermission.COMPANY_VERIFICATION_READ);
        requireLimit(pendingLimit);
        Instant now = Instant.now();
        DashboardPeriod period = DashboardPeriod.resolve(from, to, groupBy, now);
        DashboardResponse.Companies summary = repository.companies(period, pendingLimit);
        List<DashboardResponse.TrendPoint> series =
                period.series(repository.trend(AdminDashboardRepository.Resource.COMPANIES, period));
        return new DashboardResponse<>(now, DashboardResponse.Period.from(period), summary, series);
    }

    public DashboardResponse<DashboardResponse.Posts> posts(LocalDate from, LocalDate to,
            DashboardPeriod.GroupBy groupBy, int pendingLimit) {
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        requireLimit(pendingLimit);
        Instant now = Instant.now();
        DashboardPeriod period = DashboardPeriod.resolve(from, to, groupBy, now);
        // Reuse the actual publication predicate instead of treating ACTIVE as publicly visible.
        long visible = posts.count(PostPublicationPolicy.openSpecification(now));
        long highRisk = posts.count(AdminPostRiskSpecification.visibleHighRisk(now));
        DashboardResponse.Posts summary = repository.posts(period, pendingLimit, visible, highRisk);
        List<DashboardResponse.TrendPoint> series =
                period.series(repository.trend(AdminDashboardRepository.Resource.POSTS, period));
        return new DashboardResponse<>(now, DashboardResponse.Period.from(period), summary, series);
    }

    public DashboardResponse<DashboardResponse.Applications> applications(
            LocalDate from, LocalDate to, DashboardPeriod.GroupBy groupBy) {
        access.requireAdmin(ApplicationPermission.APPLICATION_ADMIN_READ);
        Instant now = Instant.now();
        DashboardPeriod period = DashboardPeriod.resolve(from, to, groupBy, now);
        DashboardResponse.Applications summary = repository.applications(period);
        List<DashboardResponse.TrendPoint> series =
                period.series(repository.trend(AdminDashboardRepository.Resource.APPLICATIONS, period));
        return new DashboardResponse<>(now, DashboardResponse.Period.from(period), summary, series);
    }

    private void requireLimit(int limit) {
        if (limit < 1 || limit > 20) {
            throw new BadRequestException("pendingLimit must be between 1 and 20");
        }
    }
}

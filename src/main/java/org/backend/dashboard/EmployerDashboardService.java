package org.backend.dashboard;

import org.backend.application.enums.ApplicationStatus;
import org.backend.application.repository.ApplicationRepository;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.interview.enums.InterviewStatus;
import org.backend.interview.repository.InterviewRepository;
import org.backend.post.enums.PostStatus;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

@Service
public class EmployerDashboardService {
    private final UserService userService;
    private final CompanyRepository companyRepository;
    private final EmployerPostRepository employerPostRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;

    public EmployerDashboardService(
            UserService userService,
            CompanyRepository companyRepository,
            EmployerPostRepository employerPostRepository,
            ApplicationRepository applicationRepository,
            InterviewRepository interviewRepository) {
        this.userService = userService;
        this.companyRepository = companyRepository;
        this.employerPostRepository = employerPostRepository;
        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
    }

    @Transactional(readOnly = true)
    public EmployerDashboardOverviewResponse overview() {
        Long employerId = userService.getCurrentUserLogin().getId();
        Company company = companyRepository.findByOwnerId(employerId).orElse(null);

        Map<PostStatus, Long> postsByStatus = zeroCounts(PostStatus.class);
        employerPostRepository.countByStatusForEmployer(employerId)
                .forEach(row -> postsByStatus.put((PostStatus) row[0], (Long) row[1]));

        Map<ApplicationStatus, Long> applicationsByStatus = zeroCounts(ApplicationStatus.class);
        applicationRepository.countByStatusForEmployer(employerId)
                .forEach(row -> applicationsByStatus.put((ApplicationStatus) row[0], (Long) row[1]));

        return new EmployerDashboardOverviewResponse(
                company == null ? null : company.getId(),
                company == null ? null : company.getName(),
                company == null ? null : company.getVerificationStatus(),
                postsByStatus.values().stream().mapToLong(Long::longValue).sum(),
                postsByStatus,
                applicationsByStatus.values().stream().mapToLong(Long::longValue).sum(),
                applicationsByStatus,
                interviewRepository.countByEmployer_IdAndScheduledAtAfterAndStatusIn(
                        employerId, Instant.now(), InterviewStatus.OPEN));
    }

    private static <E extends Enum<E>> Map<E, Long> zeroCounts(Class<E> enumType) {
        Map<E, Long> counts = new EnumMap<>(enumType);
        for (E value : enumType.getEnumConstants()) counts.put(value, 0L);
        return counts;
    }
}

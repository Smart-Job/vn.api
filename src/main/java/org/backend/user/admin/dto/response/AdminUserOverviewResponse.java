package org.backend.user.admin.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplicationStatus;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.enums.PostStatus;

import java.util.Map;

@Getter
@Builder
public class AdminUserOverviewResponse {

    private AdminUserDetailResponse user;
    private Long companyId;
    private String companyName;
    private CompanyVerificationStatus companyVerificationStatus;
    private long resumeCount;
    private long submittedApplicationCount;
    private long receivedApplicationCount;
    private long employerPostCount;
    private Map<ApplicationStatus, Long> submittedApplicationsByStatus;
    private Map<ApplicationStatus, Long> receivedApplicationsByStatus;
    private Map<PostStatus, Long> postsByStatus;
    private java.time.Instant generatedAt;
    private Map<String,AdminUserRelatedResource> relatedResources;
}

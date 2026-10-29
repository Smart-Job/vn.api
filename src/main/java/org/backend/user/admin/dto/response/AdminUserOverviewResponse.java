package org.backend.user.admin.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.enums.PostStatus;

import java.util.Map;

@Getter
@Builder
public class AdminUserOverviewResponse {

    private Long userId;
    private Long companyId;
    private String companyName;
    private CompanyVerificationStatus companyVerificationStatus;
    private Long employerPostCount;
    private Map<PostStatus, Long> postsByStatus;
    private java.time.Instant generatedAt;
    private Map<String,AdminUserRelatedResource> relatedResources;
}

package org.backend.company.dto.response.admin;

import lombok.Builder;
import lombok.Getter;
import org.backend.application.enums.ApplicationStatus;
import org.backend.post.enums.PostStatus;

import java.util.Map;

@Getter
@Builder
public class AdminCompanyOverviewResponse {

    private AdminCompanyDetailResponse company;
    private long postCount;
    private long applicationCount;
    private Map<PostStatus, Long> postsByStatus;
    private Map<ApplicationStatus, Long> applicationsByStatus;
}

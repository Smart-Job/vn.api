package org.backend.company.dto.response.admin;

import org.backend.post.enums.PostStatus;
import java.time.Instant;
import java.util.Map;

/** Admin-only statistics; the existing shared company response remains unchanged. */
public record AdminCompanyOverviewSummary(Long companyId,Long postCount,
        Map<PostStatus,Long> postsByStatus,Instant generatedAt) { }

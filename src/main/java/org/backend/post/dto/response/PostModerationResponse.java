package org.backend.post.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.enums.PostStatus;
import java.time.Instant;

@Getter
@Builder
public class PostModerationResponse {
    private Long id;
    private Long companyId;
    private String title;
    private long version;
    private long contentRevision;
    private Long submittedRevision;
    private Long approvedRevision;
    private PostStatus status;
    private PostModerationStatus moderationStatus;
    private String moderationReason;
    private Instant reviewSubmittedAt;
    private Instant lastReviewedAt;
    private boolean publicationHeld;
    private boolean legacyRejectionHeld;
    private Instant lastModeratedAt;

    public static PostModerationResponse from(EmployerPost post, AdminPostReviewFields state) {
        return PostModerationResponse.builder().id(post.getId())
                .companyId(post.getCompany().getId()).title(post.getTitle()).version(state.version())
                .contentRevision(state.contentRevision()).submittedRevision(state.submittedRevision())
                .approvedRevision(state.approvedRevision()).status(post.getStatus())
                .moderationStatus(state.moderationStatus()).moderationReason(state.moderationReason())
                .reviewSubmittedAt(null).lastReviewedAt(state.lastReviewedAt()).publicationHeld(state.publicationHeld())
                .legacyRejectionHeld(state.legacyRejectionHeld()).lastModeratedAt(state.lastReviewedAt()).build();
    }
}

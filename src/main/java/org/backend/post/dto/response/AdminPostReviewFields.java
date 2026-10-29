package org.backend.post.dto.response;

import org.backend.post.enums.PostModerationStatus;
import java.time.Instant;

/** Admin-only view of review evidence; no columns are added to employer_posts. */
public record AdminPostReviewFields(long version, long contentRevision, Long submittedRevision,
        Long approvedRevision, PostModerationStatus moderationStatus, String moderationReason,
        Instant reviewSubmittedAt, Instant lastReviewedAt, boolean publicationHeld) {
    @com.fasterxml.jackson.annotation.JsonProperty("legacyRejectionHeld")
    public boolean legacyRejectionHeld() {
        return publicationHeld && moderationStatus==PostModerationStatus.REJECTED;
    }
    @com.fasterxml.jackson.annotation.JsonProperty("lastModeratedAt")
    public Instant lastModeratedAt() { return lastReviewedAt; }
}

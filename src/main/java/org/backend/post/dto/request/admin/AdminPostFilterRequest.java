package org.backend.post.dto.request.admin;

import lombok.Getter;
import lombok.Setter;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.enums.PostModerationStatus;

@Getter @Setter
public class AdminPostFilterRequest extends EmployerPostFilterRequest {
    @io.swagger.v3.oas.annotations.media.Schema(description = "Only currently public posts with a completed HIGH AI assessment when true.")
    private Boolean visibleHighRiskOnly;
    private PostModerationStatus moderationStatus;
    private Boolean publicationHeld;
}

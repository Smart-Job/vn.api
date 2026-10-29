package org.backend.post.dto.request.admin;

import lombok.Getter;
import lombok.Setter;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.enums.PostModerationStatus;

@Getter @Setter
public class AdminPostFilterRequest extends EmployerPostFilterRequest {
    private PostModerationStatus moderationStatus;
    private Boolean publicationHeld;
}

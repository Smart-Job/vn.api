package org.backend.post.dto.request.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PostRejectRequest extends PostReviewRequest {
    @NotBlank @Size(max = 500)
    private String reason;
}

package org.backend.post.dto.request.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.post.dto.request.PostVersionRequest;

@Getter
@Setter
public class PostReviewRequest extends PostVersionRequest {
    @NotNull @PositiveOrZero
    private Long expectedContentRevision;
    @Size(max = 500)
    private String note;
}

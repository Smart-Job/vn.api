package org.backend.post.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.post.enums.PostStatus;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateEmployerPostStatusRequest {

    @NotNull(message = "EMPLOYER_POST_VALID_STATUS_REQUIRED")
    private PostStatus status;
}


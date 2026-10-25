package org.backend.post.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PostVersionRequest {
    @NotNull @PositiveOrZero
    private Long expectedVersion;
}

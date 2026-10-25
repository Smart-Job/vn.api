package org.backend.lookup.dto.request;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class LookupStatusRequest {
    @NotNull private Boolean active;
    @NotNull @PositiveOrZero private Long expectedVersion;
    @NotBlank @Size(max = 500) private String reason;
}

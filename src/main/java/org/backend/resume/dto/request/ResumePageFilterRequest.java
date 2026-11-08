package org.backend.resume.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Getter
@Setter
public abstract class ResumePageFilterRequest {

    @Min(0)
    private Integer page = 0;

    @Min(1)
    @Max(100)
    private Integer size = 20;

    @Schema(description = "Inclusive creation timestamp (ISO-8601 with timezone).")
    private Instant createdFrom;
    @Schema(description = "Exclusive creation timestamp (ISO-8601 with timezone).")
    private Instant createdTo;
}

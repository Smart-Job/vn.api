package org.backend.resume.dto.request;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResumeVersionFilterRequest extends ResumePageFilterRequest {

    @Min(1)
    private Integer minVersionNo;

    @Min(1)
    private Integer maxVersionNo;

    private Boolean restored;
}

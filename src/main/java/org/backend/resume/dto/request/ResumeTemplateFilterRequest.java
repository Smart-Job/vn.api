package org.backend.resume.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResumeTemplateFilterRequest extends ResumePageFilterRequest {

    @Size(max = 100)
    private String keyword;

    private Boolean active;
}

package org.backend.resume.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ResumeSectionFilterRequest extends ResumePageFilterRequest {

    @Size(max = 100)
    private String keyword;

    @Pattern(regexp = "SYSTEM|GENERIC")
    private String kind;
}

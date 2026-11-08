package org.backend.resume.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.backend.resume.enums.ResumeSource;

@Getter
@Setter
public class ResumeFilterRequest extends ResumePageFilterRequest {

    @Size(max = 150)
    private String keyword;

    private Boolean primary;

    @Size(max = 50)
    private String templateCode;

    private ResumeSource resumeSource;
}

package org.backend.resume.dto.request.admin;

import lombok.Getter;
import lombok.Setter;
import org.backend.resume.dto.request.UpdateResumeTemplateRequest;

@Getter @Setter
public class AdminUpdateResumeTemplateRequest extends UpdateResumeTemplateRequest {
    @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero
    private Long expectedVersion;
}

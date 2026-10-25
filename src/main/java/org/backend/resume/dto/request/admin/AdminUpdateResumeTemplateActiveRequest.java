package org.backend.resume.dto.request.admin;

import lombok.Getter;
import lombok.Setter;
import org.backend.resume.dto.request.UpdateResumeTemplateActiveRequest;

@Getter @Setter
public class AdminUpdateResumeTemplateActiveRequest extends UpdateResumeTemplateActiveRequest {
    @jakarta.validation.constraints.NotNull @jakarta.validation.constraints.PositiveOrZero
    private Long expectedVersion;
}

package org.backend.application.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChangeApplicationResumeRequest {

    @NotNull(message = "APPLICATION_VALID_RESUME_REQUIRED")
    private Long resumeId;

    @NotNull(message = "APPLICATION_VALID_RESUME_VERSION_REQUIRED")
    private Integer versionNo;

    @NotNull(message = "APPLICATION_VALID_VERSION_REQUIRED")
    private Long version;
}

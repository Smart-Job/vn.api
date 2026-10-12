package org.backend.application.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.backend.application.enums.ApplicationResumeSource;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class SubmitApplicationRequest {

    private ApplicationResumeSource resumeSource = ApplicationResumeSource.BUILDER;

    @NotNull(message = "APPLICATION_VALID_RESUME_REQUIRED")
    private Long resumeId;

    @NotNull(message = "APPLICATION_VALID_RESUME_VERSION_REQUIRED")
    private Integer versionNo;

    @NotBlank(message = "APPLICATION_VALID_FULL_NAME_REQUIRED")
    @Size(max = 100, message = "APPLICATION_VALID_FULL_NAME_MAX_100")
    private String fullName;

    @NotBlank(message = "APPLICATION_VALID_EMAIL_REQUIRED")
    @Email(message = "APPLICATION_VALID_EMAIL_INVALID")
    @Size(max = 100, message = "APPLICATION_VALID_EMAIL_MAX_100")
    private String email;

    @NotBlank(message = "APPLICATION_VALID_PHONE_REQUIRED")
    @Pattern(regexp = "^(0|\\+84)[0-9]{9,10}$", message = "APPLICATION_VALID_PHONE_INVALID")
    private String phone;

    @Size(max = 3000, message = "APPLICATION_VALID_COVER_LETTER_MAX_3000")
    private String coverLetter;
}

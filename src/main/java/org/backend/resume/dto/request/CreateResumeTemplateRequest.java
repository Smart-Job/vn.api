package org.backend.resume.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CreateResumeTemplateRequest {

    @NotBlank
    @Pattern(regexp = "[a-z][a-z0-9_-]{1,49}")
    private String code;

    @NotBlank
    @Size(max = 100)
    private String name;

    @Size(max = 100)
    private String nameEn;

    @Size(max = 255)
    private String description;

    @Size(max = 255)
    private String descriptionEn;

    private Boolean active;

    @NotBlank
    private String templateHtml;

    private Long thumbnailFileId;
}

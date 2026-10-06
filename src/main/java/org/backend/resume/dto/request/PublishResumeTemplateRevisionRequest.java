package org.backend.resume.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PublishResumeTemplateRevisionRequest {

    @NotBlank
    private String templateHtml;

    private Long thumbnailFileId;
}

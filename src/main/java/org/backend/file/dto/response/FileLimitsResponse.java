package org.backend.file.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

@Getter
@Builder
public class FileLimitsResponse {

    private Long maxFileSize;
    private Long maxVideoFileSize;
    private Long maxTotalFileSize;
    private List<String> allowedDocumentExtensions;
    private List<String> allowedImageExtensions;
    private List<String> allowedBusinessRegistrationExtensions;
    private List<String> allowedVideoExtensions;
}

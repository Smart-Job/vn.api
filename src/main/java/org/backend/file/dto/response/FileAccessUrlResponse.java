package org.backend.file.dto.response;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class FileAccessUrlResponse {

    private String url;
}

package org.backend.file.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashSet;
import java.util.Set;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.file-storage")
public class FileStorageProperties {

    private String rootDir = "/var/smart-job/uploads";

    private String publicUrlPrefix = "/api/v1/files";

    /** Absolute origin of the API (e.g. https://api.phhjob.click); falls back to the current request when empty. */
    private String publicBaseUrl;

    private long maxFileSize = 5 * 1024 * 1024L;

    private long maxVideoFileSize = 100 * 1024 * 1024L;

    private long maxTotalFileSize = 100 * 1024 * 1024L;

    private Set<String> allowedDocumentExtensions = new LinkedHashSet<>(Set.of("pdf", "doc", "docx", "xls", "xlsx"));

    private Set<String> allowedImageExtensions = new LinkedHashSet<>(Set.of("jpg", "jpeg", "png"));

    private Set<String> allowedBusinessRegistrationExtensions = new LinkedHashSet<>(Set.of("pdf", "jpg", "jpeg", "png"));

    private Set<String> allowedVideoExtensions = new LinkedHashSet<>(Set.of("mp4", "mov"));
}

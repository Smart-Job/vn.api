package org.backend.file.service;

import jakarta.annotation.PostConstruct;
import org.backend.file.config.FileStorageProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@Component
public class FileUrlResolver {

    private static FileUrlResolver instance;

    private final FileStorageProperties fileStorageProperties;

    public FileUrlResolver(FileStorageProperties fileStorageProperties) {
        this.fileStorageProperties = fileStorageProperties;
    }

    @PostConstruct
    void registerInstance() {
        instance = this;
    }

    /**
     * Static access for DTO factory methods. File paths are stored relative (/api/v1/files/{id}/download)
     * and only turned into absolute URLs when returned to clients.
     */
    public static String absolute(String path) {
        return instance == null ? path : instance.toAbsoluteUrl(path);
    }

    /** Absolute download URL of a stored file, or null when there is no file. */
    public static String forFileId(Long fileId) {
        if (fileId == null) {
            return null;
        }
        return instance == null ? null : instance.toAbsoluteUrl(instance.filePathOf(fileId));
    }

    public static List<String> absolute(List<String> paths) {
        return paths == null ? List.of() : paths.stream().map(FileUrlResolver::absolute).toList();
    }

    public String filePathOf(Long fileId) {
        String prefix = fileStorageProperties.getPublicUrlPrefix();
        if (prefix == null || prefix.isBlank()) {
            prefix = "/api/v1/files";
        }
        return prefix.replaceAll("/+$", "") + "/" + fileId + "/download";
    }

    public String toAbsoluteUrl(String path) {
        String configuredBaseUrl = fileStorageProperties.getPublicBaseUrl();
        if (configuredBaseUrl != null && !configuredBaseUrl.isBlank()) {
            return toAbsoluteUrl(path, configuredBaseUrl);
        }
        try {
            return toAbsoluteUrl(path, ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString());
        } catch (IllegalStateException exception) {
            return path;
        }
    }

    public String toAbsoluteUrl(String path, String baseUrl) {
        if (path == null || path.isBlank() || path.startsWith("http://") || path.startsWith("https://")) {
            return path;
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            return path;
        }
        String normalizedBaseUrl = baseUrl.replaceAll("/+$", "");
        String normalizedPath = path.startsWith("/") ? path : "/" + path;
        return normalizedBaseUrl + normalizedPath;
    }
}

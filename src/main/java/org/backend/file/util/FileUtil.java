package org.backend.file.util;

import org.backend.file.enums.FileType;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class FileUtil {

    private FileUtil() {
    }

    public static String extensionOf(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "";
        }

        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return "";
        }

        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    public static Optional<MediaType> mediaTypeOf(MultipartFile file) {
        String originalFilename = file == null ? null : file.getOriginalFilename();
        Optional<MediaType> detected = MediaTypeFactory.getMediaType(originalFilename == null ? "" : originalFilename);
        if (detected.isPresent()) {
            return detected;
        }

        String contentType = file == null ? null : file.getContentType();
        if (contentType == null || contentType.isBlank()) {
            return Optional.empty();
        }

        try {
            return Optional.of(MediaType.parseMediaType(contentType));
        } catch (IllegalArgumentException exception) {
            return Optional.empty();
        }
    }

    public static boolean isAllowedExtension(FileType fileType, String extension, Set<String> documents, Set<String> images, Set<String> businessRegistrations, Set<String> videos) {
        if (extension == null || extension.isBlank()) {
            return false;
        }

        String normalizedExtension = extension.toLowerCase(Locale.ROOT);
        if (fileType == FileType.DOCUMENT || fileType == FileType.RESUME_SOURCE) {
            return contains(documents, normalizedExtension);
        }
        if (fileType == FileType.BUSINESS_REGISTRATION) {
            return contains(businessRegistrations, normalizedExtension);
        }
        if (fileType == FileType.RESUME_VIDEO) {
            return contains(videos, normalizedExtension);
        }
        if (fileType == FileType.FAQ) {
            return contains(images, normalizedExtension) || contains(videos, normalizedExtension);
        }
        if (FileType.isImageFile(fileType)) {
            return contains(images, normalizedExtension);
        }
        return false;
    }

    public static boolean isVideoExtension(String extension, Set<String> videos) {
        return contains(videos, extension == null ? null : extension.toLowerCase(Locale.ROOT));
    }

    private static boolean contains(Set<String> values, String value) {
        if (values == null || value == null) {
            return false;
        }
        return values.stream().anyMatch(item -> item != null && item.trim().equalsIgnoreCase(value));
    }
}

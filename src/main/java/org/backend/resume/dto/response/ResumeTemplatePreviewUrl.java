package org.backend.resume.dto.response;

import org.backend.file.service.FileUrlResolver;

import java.util.Set;

/** Bundled preview used when a published template has no uploaded thumbnail. */
final class ResumeTemplatePreviewUrl {
    private static final Set<String> BUNDLED_CODES = Set.of(
            "heritage-brown", "executive-navy", "atelier-sage", "modern-graphite");

    private ResumeTemplatePreviewUrl() {}

    static String resolve(String code, Integer revisionNo, Long thumbnailFileId) {
        if (thumbnailFileId != null) return FileUrlResolver.forFileId(thumbnailFileId);
        return revisionNo != null && revisionNo >= 1 && revisionNo <= 2 && BUNDLED_CODES.contains(code)
                ? FileUrlResolver.absolute("/resume-template-previews/" + code + ".png")
                : null;
    }
}

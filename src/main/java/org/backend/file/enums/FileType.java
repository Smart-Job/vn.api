package org.backend.file.enums;

import java.util.Arrays;
import java.util.Locale;

public enum FileType {
    DOCUMENT("document"),
    AVATAR("avatar"),
    IMAGE("image"),
    FAQ("faq"),
    RESUME_VIDEO("resume-video"),
    RESUME_AVATAR("resume-avatar"),
    /** Original CV file of an imported resume; private to its owner like RESUME_AVATAR. */
    RESUME_SOURCE("resume-source"),
    COMPANY_LOGO("company-logo"),
    COMPANY_COVER("company-cover"),
    BUSINESS_REGISTRATION("business-registration"),
    POST_IMAGE("post-image"),
    PUSH_NOTIFICATION_IMAGE("push-notification-image"),
    COMPANY_IMG("company-img")
    ;

    private final String type;

    FileType(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }

    public static FileType fromString(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalizedValue = normalize(value);
        return Arrays.stream(values())
                .filter(fileType -> normalize(fileType.name()).equals(normalizedValue)
                        || normalize(fileType.type).equals(normalizedValue))
                .findFirst()
                .orElse(null);
    }

    public static boolean isImageFile(FileType fileType) {
        return fileType == AVATAR
                || fileType == RESUME_AVATAR
                || fileType == IMAGE
                || fileType == FAQ
                || fileType == COMPANY_LOGO
                || fileType == COMPANY_COVER
                || fileType == POST_IMAGE
                || fileType == PUSH_NOTIFICATION_IMAGE
                || fileType == COMPANY_IMG
                ;
    }

    /** Only the owner may read these (admins included in the deny). */
    public static boolean isPrivateFile(FileType fileType) {
        return fileType == RESUME_AVATAR || fileType == RESUME_SOURCE;
    }

    public static boolean isVideoFile(FileType fileType) {
        return fileType == RESUME_VIDEO;
    }

    private static String normalize(String value) {
        return value.trim()
                .toLowerCase(Locale.ROOT)
                .replace("_", "-");
    }
}

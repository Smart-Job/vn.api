package org.backend.file.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.file.entity.CommonFile;
import org.backend.file.enums.FileType;
import org.backend.file.util.FileUtil;

import java.time.Instant;

@Getter
@Builder
public class FileResponse {

    private Long id;
    private String fileName;
    private String filePath;
    private String viewUrl;
    private String downloadUrl;
    private String type;
    private String contentType;
    private Long sizeBytes;
    private String extension;
    private boolean image;
    private boolean video;
    private Instant createdAt;
    private Instant lastModifiedAt;

    public static FileResponse from(CommonFile file) {
        if (file == null) {
            return null;
        }

        String contentType = file.getContentType();
        boolean isVideo = isVideo(file.getType(), contentType);
        boolean isImage = isImage(file.getType(), contentType, isVideo);
        String filePath = file.getFilePath();

        return FileResponse.builder()
                .id(file.getId())
                .fileName(file.getFileName())
                .filePath(filePath)
                .viewUrl(filePath)
                .downloadUrl(filePath == null ? null : filePath + "?download=true")
                .type(file.getType() == null ? null : file.getType().getType())
                .contentType(contentType)
                .sizeBytes(file.getSizeBytes())
                .extension(FileUtil.extensionOf(file.getFileName()))
                .image(isImage)
                .video(isVideo)
                .createdAt(file.getCreatedAt())
                .lastModifiedAt(file.getLastModifiedAt())
                .build();
    }

    private static boolean isImage(FileType fileType, String contentType, boolean isVideo) {
        if (contentType != null && contentType.toLowerCase().startsWith("image/")) {
            return true;
        }
        return !isVideo && FileType.isImageFile(fileType);
    }

    private static boolean isVideo(FileType fileType, String contentType) {
        if (contentType != null && contentType.toLowerCase().startsWith("video/")) {
            return true;
        }
        return FileType.isVideoFile(fileType);
    }
}

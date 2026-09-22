package org.backend.file.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.file.entity.CommonFile;

@Getter
@Builder
public class FileResponse {

    private Long id;
    private String filePath;
    private String type;
    private String fileName;
    private String key;

    public static FileResponse from(CommonFile file) {
        return from(file, file == null ? null : file.getFilePath());
    }

    public static FileResponse from(CommonFile file, String filePath) {
        if (file == null) {
            return null;
        }

        String type = file.getType() == null ? null : file.getType().getType();
        String fileName = file.getFileName();
        return FileResponse.builder()
                .id(file.getId())
                .filePath(filePath)
                .type(type)
                .fileName(fileName)
                .key(type == null || fileName == null ? null : type + "/" + fileName)
                .build();
    }
}

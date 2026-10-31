package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.file.dto.response.FileResponse;
import org.backend.resume.entity.Resume;

import java.time.Instant;

@Getter
@Builder
public class ResumeDetailResponse {
    private Long id;
    private String title;
    private boolean primary;
    private Instant createdAt;
    private Instant lastSavedAt;
    private ResumeContentResponse version;
    /** Original file of a resume created by POST /resumes/import; null otherwise. Download is owner-only. */
    private FileResponse sourceFile;

    public static ResumeDetailResponse from(Resume resume, ResumeContentResponse version, FileResponse sourceFile) {
        return ResumeDetailResponse.builder().id(resume.getId()).title(resume.getTitle())
                .primary(resume.isPrimary()).createdAt(resume.getCreatedAt())
                .lastSavedAt(resume.getLastModifiedAt()).version(version).sourceFile(sourceFile).build();
    }
}

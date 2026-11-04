package org.backend.resume.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.file.dto.response.FileResponse;
import org.backend.file.service.FileUrlResolver;
import org.backend.resume.entity.Resume;
import org.backend.resume.enums.ResumeSource;

import java.time.Instant;

@Getter
@Builder
public class ResumeDetailResponse {
    private Long id;
    private String title;
    private boolean primary;
    private ResumeSource resumeSource;
    private Long avatarFileId;
    private String avatarUrl;
    private Instant createdAt;
    private Instant lastSavedAt;
    private ResumeContentResponse version;
    /** Original file of a resume created by POST /resumes/import; null otherwise. Download is owner-only. */
    private FileResponse sourceFile;

    public static ResumeDetailResponse from(Resume resume, ResumeContentResponse version, FileResponse sourceFile) {
        return ResumeDetailResponse.builder().id(resume.getId()).title(resume.getTitle())
                .primary(resume.isPrimary()).resumeSource(resume.getResumeSource())
                .avatarFileId(resume.getAvatarFileId())
                .avatarUrl(FileUrlResolver.forFileId(resume.getAvatarFileId()))
                .createdAt(resume.getCreatedAt())
                .lastSavedAt(resume.getLastModifiedAt()).version(version).sourceFile(sourceFile).build();
    }
}
